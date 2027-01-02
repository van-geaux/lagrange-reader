package com.vangeaux.lagrange

import android.Manifest
import android.os.Build
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.text.Html
import android.util.DisplayMetrics
import android.util.LruCache
import android.view.WindowManager
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StarHalf
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import com.vangeaux.lagrange.provider.librarysource.LibrarySource
import com.vangeaux.lagrange.provider.librarysource.LIBRARY_SOURCES_ROOT_TARGET
import com.vangeaux.lagrange.provider.librarysource.LibrarySourceAddMenu
import com.vangeaux.lagrange.provider.librarysource.LibraryDefinition
import com.vangeaux.lagrange.provider.librarysource.LibraryDefinitionAddMenu
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_LIBRARY_SOURCE
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_WEBDAV
import com.vangeaux.lagrange.provider.librarysource.libraryDefinitionRootBinding
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.atan2
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.math.BigDecimal
import java.math.RoundingMode
import com.vangeaux.lagrange.navigation.AboutDestination
import com.vangeaux.lagrange.navigation.AchievementsDestination
import com.vangeaux.lagrange.navigation.AnnotationsDestination
import com.vangeaux.lagrange.navigation.AppDestination
import com.vangeaux.lagrange.navigation.AuthorDetailDestination
import com.vangeaux.lagrange.navigation.AuthorsCatalogDestination
import com.vangeaux.lagrange.navigation.BookDetailDestination
import com.vangeaux.lagrange.navigation.BreadcrumbNode
import com.vangeaux.lagrange.navigation.BreadcrumbPathBuilder
import com.vangeaux.lagrange.navigation.CollectionDetailDestination
import com.vangeaux.lagrange.navigation.CollectionsDestination
import com.vangeaux.lagrange.navigation.DownloadsDestination
import com.vangeaux.lagrange.navigation.GenreBooksDestination
import com.vangeaux.lagrange.navigation.HomeDestination
import com.vangeaux.lagrange.navigation.HomeSectionDestination
import com.vangeaux.lagrange.navigation.LibrariesDestination
import com.vangeaux.lagrange.navigation.MainDestinationCatalog
import com.vangeaux.lagrange.navigation.MeDestination
import com.vangeaux.lagrange.navigation.ModalContentLabelProvider
import com.vangeaux.lagrange.navigation.NavEntry
import com.vangeaux.lagrange.navigation.NavEntryId
import com.vangeaux.lagrange.navigation.NavigationState
import com.vangeaux.lagrange.navigation.NavigationStateSaver
import com.vangeaux.lagrange.navigation.OptionsDestination
import com.vangeaux.lagrange.navigation.PresentationKind
import com.vangeaux.lagrange.navigation.PrimaryRoot
import com.vangeaux.lagrange.navigation.SearchDestination
import com.vangeaux.lagrange.navigation.SeriesCatalogDestination
import com.vangeaux.lagrange.navigation.SeriesDetailDestination
import com.vangeaux.lagrange.navigation.SeriesGenreListDestination
import com.vangeaux.lagrange.navigation.SettingsCategoryDestination
import com.vangeaux.lagrange.navigation.SettingsSubpageDestination
import com.vangeaux.lagrange.navigation.StatisticsDestination
import com.vangeaux.lagrange.navigation.primaryNavigationDirection

enum class HomeSection(val title: String, @StringRes val titleRes: Int) {
    CURRENTLY_READING("Currently reading", R.string.browse_currently_reading),
    ON_DECK("On deck", R.string.browse_on_deck),
    WANT_TO_READ("Want to read", R.string.browse_want_to_read),
    RECENTLY_ADDED_BOOKS("Recently added books", R.string.browse_recently_added_books),
    RECENTLY_RELEASED_BOOKS("Recently released books", R.string.browse_recently_released_books),
    RECENTLY_ADDED_SERIES("Recently added series", R.string.browse_recently_added_series),
    RECENTLY_UPDATED_SERIES("Recently updated series", R.string.browse_recently_updated_series),
    RECENTLY_READ("Recently read books", R.string.browse_recently_read_books)
}

internal fun HomeSection.recentBooksFilter(): BookBrowseFilter = when (this) {
    HomeSection.RECENTLY_ADDED_BOOKS,
    HomeSection.RECENTLY_RELEASED_BOOKS,
    HomeSection.RECENTLY_ADDED_SERIES -> BookBrowseFilter(
        sort = BookSortOption.ADDED,
        direction = SortDirection.DESCENDING
    )
    HomeSection.RECENTLY_UPDATED_SERIES -> BookBrowseFilter(
        sort = BookSortOption.UPDATED,
        direction = SortDirection.DESCENDING
    )
    HomeSection.RECENTLY_READ -> BookBrowseFilter(
        sort = BookSortOption.LAST_READ,
        direction = SortDirection.DESCENDING
    )
    else -> BookBrowseFilter()
}
internal enum class LibraryTab(@StringRes val labelRes: Int) {
    RECOMMENDED(R.string.browse_recommended),
    BROWSE(R.string.browse_browse)
}

internal fun libraryTabForAvailability(
    tab: LibraryTab,
    recommendationsAvailable: Boolean
): LibraryTab = if (recommendationsAvailable) tab else LibraryTab.BROWSE

internal data class DownloadActivitySummary(
    val activeCount: Int,
    val waitingCount: Int,
    val attentionCount: Int
) {
    val hasAttention: Boolean get() = attentionCount > 0
    val hasActivity: Boolean get() = activeCount > 0 || waitingCount > 0 || hasAttention
}

internal fun downloadActivitySummary(state: BrowserState): DownloadActivitySummary =
    DownloadActivitySummary(
        activeCount = state.downloadingFileIds.size,
        waitingCount = state.queuedDownloadFileIds.size,
        attentionCount = (
            state.failedDownloadFileIds +
                state.permissionDeniedDownloadFileIds
            ).size
    )


private const val NAVIGATION_PREFETCH_DELAY_MILLIS = 250L

private data class SeriesCatalogUiCacheKey(
    val serverUrl: String,
    val profileId: String?,
    val sessionGeneration: Int,
    val persistenceKey: String,
    val filter: SeriesCatalogFilter,
    val loadAllPages: Boolean,
    val cacheRevision: Long
)

private val seriesCatalogUiCache = UiContentCache<SeriesCatalogUiCacheKey, SeriesCatalogPage>(12)

private data class AuthorsCatalogUiCacheKey(
    val scope: String,
    val query: String?,
    val cacheRevision: Long
)

private val authorsCatalogUiCache = UiContentCache<AuthorsCatalogUiCacheKey, AuthorCatalogPage>(8)

private data class CollectionsCatalogUiCacheKey(
    val scope: String,
    val cacheRevision: Long
)

private data class CollectionsCatalogUiCacheValue(
    val entries: List<BookCollection>,
    val fetchedAtElapsedMillis: Long
)

private val collectionsCatalogUiCache =
    UiContentCache<CollectionsCatalogUiCacheKey, CollectionsCatalogUiCacheValue>(2)

private suspend fun warmupCacheQuietly(block: suspend () -> Unit) {
    try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Throwable) {
        // Best-effort warming must never surface an error over the active screen.
    }
}

internal suspend fun runUiCacheWarmup(
    tasks: List<suspend () -> Unit>,
    concurrency: Int = 2
) {
    val slots = Semaphore(concurrency.coerceAtLeast(1))
    coroutineScope {
        tasks.forEach { task ->
            launch {
                slots.withPermit {
                    withTimeoutOrNull(UI_CACHE_WARMUP_TASK_TIMEOUT_MILLIS) {
                        warmupCacheQuietly(task)
                    }
                }
            }
        }
    }
}

internal fun shouldRunUiCacheWarmup(
    state: BrowserState,
    foregroundLoads: Int
): Boolean =
    foregroundLoads == 0 &&
        !state.isRefreshing &&
        !state.isCatalogSyncing &&
        !state.isLoadingBooks &&
        !state.isLoadingLibraries &&
        !state.isOfflineSnapshot &&
        state.downloadingFileIds.isEmpty() &&
        state.queuedDownloadFileIds.isEmpty()

private const val UI_CACHE_WARMUP_START_DELAY_MILLIS = 250L
private const val UI_CACHE_WARMUP_TASK_TIMEOUT_MILLIS = 5_000L
private const val UI_SKELETON_APPEAR_DELAY_MILLIS = 120L

@Composable
internal fun rememberDelayedSkeletonVisible(
    isLoading: Boolean,
    delayMillis: Long = UI_SKELETON_APPEAR_DELAY_MILLIS
): Boolean {
    var visible by remember(isLoading) { mutableStateOf(false) }
    LaunchedEffect(isLoading) {
        if (isLoading) {
            delay(delayMillis)
            visible = true
        }
    }
    return isLoading && visible
}

@Composable
internal fun CatalogLoadingPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.testTag("catalog_loading_progress"),
        contentAlignment = Alignment.TopCenter
    ) {
        LinearProgressIndicator(
            modifier = Modifier
                .padding(top = 32.dp)
                .width(160.dp)
        )
    }
}

internal fun seriesBookTransitionDirection(isPrevious: Boolean): Int = if (isPrevious) -1 else 1

private sealed interface BrowserEntrySeed {
    data class Book(
        val snapshot: BookSelectionSnapshot,
        val openSessionHistory: Boolean = false
    ) : BrowserEntrySeed

    data class Series(val name: String?) : BrowserEntrySeed

    data class Author(val author: AuthorSummary) : BrowserEntrySeed

    data class Collection(val collection: BookCollection) : BrowserEntrySeed
}

internal enum class BrowserTransitionMotion {
    NONE,
    PRIMARY,
    FORWARD,
    BACK,
    REVERSE
}

internal data class BrowserTransitionTarget(
    val primary: PrimaryRoot,
    val entry: NavEntry,
    val motion: BrowserTransitionMotion,
    val sequence: Int
)

internal fun browserOutgoingTranslationFraction(
    motion: BrowserTransitionMotion,
    primaryDirection: Int,
    progress: Float
): Float = when (motion) {
    BrowserTransitionMotion.PRIMARY -> when {
        primaryDirection > 0 -> -progress
        primaryDirection < 0 -> progress
        else -> 0f
    }
    BrowserTransitionMotion.FORWARD -> -PageTransitionTokens.Subpage.UnderPageTravel * progress
    BrowserTransitionMotion.BACK -> progress
    BrowserTransitionMotion.REVERSE -> PageTransitionTokens.Subpage.UnderPageTravel * progress
    BrowserTransitionMotion.NONE -> 0f
}

internal fun browserIncomingTranslationFraction(
    motion: BrowserTransitionMotion,
    primaryDirection: Int,
    progress: Float
): Float {
    val remaining = 1f - progress
    return when (motion) {
        BrowserTransitionMotion.PRIMARY -> when {
            primaryDirection > 0 -> remaining
            primaryDirection < 0 -> -remaining
            else -> 0f
        }
        BrowserTransitionMotion.FORWARD -> remaining
        BrowserTransitionMotion.BACK -> -PageTransitionTokens.Subpage.UnderPageTravel * remaining
        BrowserTransitionMotion.REVERSE -> -remaining
        BrowserTransitionMotion.NONE -> 0f
    }
}

internal fun browserOutgoingZIndex(motion: BrowserTransitionMotion): Float =
    if (motion == BrowserTransitionMotion.BACK) 1f else 0f

@Composable
internal fun BrowserTransitionHost(
    target: BrowserTransitionTarget,
    outgoing: BrowserTransitionTarget?,
    navigationMotionDisabled: Boolean,
    subpageSlideDurationMillis: Int,
    tabletLayoutEnabled: Boolean,
    onFinished: (Int) -> Unit,
    content: @Composable (NavEntry) -> Unit
) {
    val animationEnabled =
        !navigationMotionDisabled &&
            target.motion != BrowserTransitionMotion.NONE &&
            outgoing != null
    val progress = remember(target.sequence) {
        Animatable(if (animationEnabled) 0f else 1f)
    }
    LaunchedEffect(target.sequence) {
        if (outgoing == null) return@LaunchedEffect
        if (!animationEnabled) {
            onFinished(target.sequence)
            return@LaunchedEffect
        }
        val primaryTransition = target.motion == BrowserTransitionMotion.PRIMARY
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = if (primaryTransition) {
                    PageTransitionTokens.PrimaryNavigation.DurationMillis
                } else {
                    subpageSlideDurationMillis
                },
                easing = if (primaryTransition) {
                    PageTransitionTokens.PrimaryNavigation.Easing
                } else {
                    PageTransitionTokens.Subpage.Easing
                }
            )
        )
        onFinished(target.sequence)
    }
    val primaryDirection = remember(outgoing?.primary, target.primary, tabletLayoutEnabled) {
        if (outgoing == null) {
            0
        } else {
            primaryNavigationDirection(
                initial = outgoing.primary,
                target = target.primary,
                tabletLayoutEnabled = tabletLayoutEnabled
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        outgoing?.let { initial ->
            key(initial.entry.id.value) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(browserOutgoingZIndex(target.motion))
                        .graphicsLayer {
                            translationX = size.width * browserOutgoingTranslationFraction(
                                motion = target.motion,
                                primaryDirection = primaryDirection,
                                progress = progress.value
                            )
                        }
                ) {
                    content(initial.entry)
                }
            }
        }
        key(target.entry.id.value) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = size.width * browserIncomingTranslationFraction(
                            motion = target.motion,
                            primaryDirection = primaryDirection,
                            progress = progress.value
                        )
                    }
            ) {
                content(target.entry)
            }
        }
    }
}

private fun entrySaveableKey(entryId: NavEntryId): String = "browser-entry-${entryId.value}"

// The widest subpage transition is 350 ms. Keep the exiting entry's saved state through that
// transition, then release it with enough margin for the final frame to commit.
private const val ENTRY_STATE_RELEASE_DELAY_MILLIS = 450L

private val EntryContentLabelsSaver = listSaver<Map<Long, String>, Any>(
    save = { labels -> labels.flatMap { (id, label) -> listOf(id, label) } },
    restore = { saved ->
        buildMap {
            var index = 0
            while (index + 1 < saved.size) {
                val id = saved[index] as? Long ?: break
                val label = saved[index + 1] as? String ?: break
                put(id, label)
                index += 2
            }
        }
    }
)

internal fun initialNavigationFor(openingScreen: DefaultOpeningScreen): NavigationState =
    when (openingScreen) {
        DefaultOpeningScreen.HOME -> NavigationState.initial(PrimaryRoot.HOME)
        DefaultOpeningScreen.LIBRARY -> NavigationState.initial(PrimaryRoot.LIBRARIES)
        DefaultOpeningScreen.LOCAL_BOOKS -> NavigationState.initial(PrimaryRoot.ME)
            .navigate(DownloadsDestination())
    }

internal fun libraryTitlePickerVisible(destination: AppDestination, state: BrowserState): Boolean =
    destination == LibrariesDestination &&
        (state.catalogNavigationStack.isEmpty() ||
            state.catalogRootTargetId == LIBRARY_SOURCES_ROOT_TARGET)

internal fun usesInContentFileLibraryNavigation(
    destination: AppDestination,
    state: BrowserState
): Boolean = destination == LibrariesDestination &&
    state.catalogRootTargetId == LIBRARY_SOURCES_ROOT_TARGET

internal fun fileLibraryTopBarBackAction(
    destination: AppDestination,
    state: BrowserState,
    backAction: (() -> Unit)?
): (() -> Unit)? = backAction.takeUnless { usesInContentFileLibraryNavigation(destination, state) }

internal fun fileLibraryTopBarBreadcrumb(
    destination: AppDestination,
    state: BrowserState,
    breadcrumb: String?
): String? = breadcrumb.takeUnless { usesInContentFileLibraryNavigation(destination, state) }

internal fun libraryIdToOpenOnLibraryScreen(state: BrowserState): String? {
    if (state.catalogRootTargetId != LIBRARY_SOURCES_ROOT_TARGET) return null
    if (state.activeCatalogTargetId != null || state.catalogNavigationStack.isNotEmpty()) return null
    return state.libraries.firstOrNull()?.id
}

internal fun libraryIdToOpenForDestination(
    destination: AppDestination,
    state: BrowserState,
    requestedLibraryId: String? = null
): String? {
    if (destination != LibrariesDestination) return null
    val requested = requestedLibraryId?.takeIf { requestedId ->
        state.libraries.any { it.id == requestedId }
    }
    if (requested != null) return requested.takeUnless { it == state.selectedLibraryId }
    return libraryIdToOpenOnLibraryScreen(state)
}

private const val HOME_PREVIEW_LIMIT = 8
private const val HOME_BOOK_SHELF = "home-book-shelf"
private const val HOME_FEATURED_BOOK_SHELF = "home-featured-book-shelf"
private const val HOME_SERIES_SHELF = "home-series-shelf"
internal const val HOME_ROW_HEADER = "home-header"
internal const val HOME_ROW_CURRENTLY_READING = "home-currently-reading"
internal const val HOME_ROW_ON_DECK = "shelf-on-deck"
internal const val HOME_ROW_WANT_TO_READ = "shelf-want-to-read"
internal const val HOME_ROW_RECENTLY_ADDED = "shelf-added-books"
internal const val HOME_ROW_RECENTLY_RELEASED = "shelf-released-books"
internal const val HOME_ROW_UPDATED_SERIES = "shelf-updated-series"
internal const val HOME_ROW_RECENTLY_READ = "shelf-recently-read"
internal const val HOME_ROW_LOCAL_BOOKS = "shelf-local-books"

/** The key of the first feed row shown, in the feed's order; null when no shelf is shown. */
internal fun homeTopRowKey(
    showHeader: Boolean,
    showCurrentlyReading: Boolean,
    showOnDeck: Boolean,
    showWantToRead: Boolean,
    showRecentlyAdded: Boolean,
    showRecentlyReleased: Boolean,
    showUpdatedSeries: Boolean,
    showRecentlyRead: Boolean,
    showLocalBooks: Boolean
): String? = when {
    showHeader -> HOME_ROW_HEADER
    showCurrentlyReading -> HOME_ROW_CURRENTLY_READING
    showOnDeck -> HOME_ROW_ON_DECK
    showWantToRead -> HOME_ROW_WANT_TO_READ
    showRecentlyAdded -> HOME_ROW_RECENTLY_ADDED
    showRecentlyReleased -> HOME_ROW_RECENTLY_RELEASED
    showUpdatedSeries -> HOME_ROW_UPDATED_SERIES
    showRecentlyRead -> HOME_ROW_RECENTLY_READ
    showLocalBooks -> HOME_ROW_LOCAL_BOOKS
    else -> null
}

/**
 * A keyed list holds its first visible row in place when a row is inserted above it. For a feed
 * resting at the top that would leave a newly shown first shelf, such as Continue reading after
 * a refresh, scrolled out of sight above the screen. When the first row changes while the list is
 * at the very top, keep it at the top. Runs during composition, before the list measures the new
 * rows, and reads the scroll position without subscribing to it.
 */
@Composable
private fun KeepHomeFeedAtTop(listState: LazyListState, topRowKey: String?) {
    // Seeded with the first top row: on the first composition nothing has changed, and the list
    // has not measured yet, so a scroll position restored after recreation must be left alone.
    val shownTopRow = remember { arrayOf(topRowKey) }
    if (topRowKey != shownTopRow[0]) {
        // canScrollBackward is false exactly when the first row sits at the top, unscrolled.
        val atTop = Snapshot.withoutReadObservation { !listState.canScrollBackward }
        if (atTop) listState.requestScrollToItem(0)
    }
    SideEffect { shownTopRow[0] = topRowKey }
}

private const val COLLECTION_CATALOG_CACHE_TTL_MILLIS = 5 * 60 * 1000L

private enum class OptionsDialog {
    THEME,
    OPENING_SCREEN,
    TABLET_MODE,
    LIBRARY_CARD_SIZE,
    CELLULAR_DOWNLOADS,
    BACKGROUND_REFRESH,
    LANGUAGE,
    CLEAR_CACHE
}

internal enum class OptionsCategory(
    @StringRes val titleRes: Int,
    @StringRes val summaryRes: Int
) {
    APPEARANCE(
        R.string.settings_category_appearance,
        R.string.settings_category_appearance_summary
    ),
    GENERAL(
        R.string.settings_category_general,
        R.string.settings_category_general_summary
    ),
    PLAYBACK(
        R.string.settings_category_playback,
        R.string.settings_category_playback_summary
    ),
    LIBRARY(
        R.string.settings_category_library,
        R.string.settings_category_library_summary
    ),
    READER(
        R.string.settings_category_reader,
        R.string.settings_category_reader_summary
    ),
    DOWNLOADS_OFFLINE(
        R.string.settings_category_downloads,
        R.string.settings_category_downloads_summary
    ),
    NETWORK_SYNC(
        R.string.settings_category_network,
        R.string.settings_category_network_summary
    ),
    PERMISSIONS(
        R.string.settings_category_permissions,
        R.string.settings_category_permissions_summary
    )
}

internal enum class ReaderConfigurationFormat {
    EPUB,
    PDF,
    COMIC
}

@StringRes
internal fun ReaderConfigurationFormat.tapZoneTutorialPreferenceTitleRes(): Int = when (this) {
    ReaderConfigurationFormat.EPUB -> R.string.settings_tap_zone_tutorial_epub
    ReaderConfigurationFormat.PDF -> R.string.settings_tap_zone_tutorial_pdf
    ReaderConfigurationFormat.COMIC -> R.string.settings_tap_zone_tutorial_comic
}

private val CATALOG_GRID_PADDING = 16.dp
private val SERIES_CATALOG_CARD_BOTTOM_PADDING = 4.dp
private val CATALOG_JUMP_RAIL_END_PADDING = 32.dp
private const val AUTO_LARGE_LIBRARY_CARD_MIN_WIDTH_DP = 600

internal fun libraryCardGridMinSize(size: LibraryCardSize): androidx.compose.ui.unit.Dp = when (size) {
        LibraryCardSize.AUTO -> error("Auto card size must be resolved for the current window")
        LibraryCardSize.SMALL -> 88.dp
        LibraryCardSize.MEDIUM -> 110.dp
        LibraryCardSize.LARGE -> 132.dp
    }

internal fun libraryBookCardWidth(size: LibraryCardSize): androidx.compose.ui.unit.Dp =
    libraryCardGridMinSize(size)

internal fun libraryGridColumnCount(
    availableWidth: androidx.compose.ui.unit.Dp,
    cardWidth: androidx.compose.ui.unit.Dp,
    spacing: androidx.compose.ui.unit.Dp
): Int = ((availableWidth + spacing) / (cardWidth + spacing))
    .let { floor(it.toDouble()).toInt() }
    .coerceAtLeast(1)

internal fun libraryShelfCardWidth(size: LibraryCardSize): androidx.compose.ui.unit.Dp = when (size) {
        LibraryCardSize.AUTO -> error("Auto card size must be resolved for the current window")
        LibraryCardSize.SMALL -> 84.dp
        LibraryCardSize.MEDIUM -> 105.dp
        LibraryCardSize.LARGE -> 126.dp
    }

private val LibraryCardSize.gridMinSize: androidx.compose.ui.unit.Dp
    get() = libraryCardGridMinSize(this)

private val LibraryCardSize.shelfWidth: androidx.compose.ui.unit.Dp
    get() = libraryShelfCardWidth(this)

internal fun catalogGridEndPadding(hasJumpRail: Boolean) =
    if (hasJumpRail) CATALOG_JUMP_RAIL_END_PADDING else CATALOG_GRID_PADDING

internal val LocalReduceMotion = staticCompositionLocalOf { false }
internal val LocalLibraryCardSize = staticCompositionLocalOf { LibraryCardSize.SMALL }
internal val LocalShowBookCardDetails = staticCompositionLocalOf { true }
internal val LocalLibrarySearchAvailable = staticCompositionLocalOf { true }

internal fun shouldShowBrowserSearchAction(showSearchAction: Boolean, librarySearchAvailable: Boolean): Boolean =
    showSearchAction && librarySearchAvailable

/** Download progress by file id, which the activity sends apart from the browser state. */
internal val LocalDownloadProgress = staticCompositionLocalOf<State<Map<String, Float>>?> { null }

/**
 * Download progress for [state]. With the activity's separate progress, a tick recomposes only the
 * caller. Without it, as when a test renders a browser state directly, it is the state's own map.
 */
@Composable
@ReadOnlyComposable
internal fun currentDownloadProgress(state: BrowserState): Map<String, Float> =
    LocalDownloadProgress.current?.value ?: state.downloadProgressByFileId

/**
 * What a book card shows about its download. Cards take this instead of the whole browser state,
 * which is a new object on every update, so a download tick or a refresh no longer recomposes
 * every unchanged card on screen.
 */
internal data class CardDownloadState(
    val isDownloading: Boolean = false,
    val failed: Boolean = false,
    val offline: Boolean = false,
    val downloadFilename: String? = null
)

internal fun BrowserState?.cardDownloadState(book: BookSummary): CardDownloadState {
    if (this == null) return CardDownloadState()
    val fileId = book.fileId
    return CardDownloadState(
        isDownloading = fileId != null && fileId in downloadingFileIds,
        failed = fileId != null && fileId in failedDownloadFileIds,
        offline = isOfflineSnapshot
    )
}

internal fun resolveLibraryCardSize(
    preference: LibraryCardSize,
    windowWidthDp: Int
): LibraryCardSize = when (preference) {
    LibraryCardSize.AUTO -> if (windowWidthDp >= AUTO_LARGE_LIBRARY_CARD_MIN_WIDTH_DP) {
        LibraryCardSize.LARGE
    } else {
        LibraryCardSize.SMALL
    }
    else -> preference
}

/** The library list card's view, which also counts a download started from another file of the book. */
internal fun BrowserState.libraryCardDownloadState(book: BookSummary): CardDownloadState {
    val fileId = book.fileId
    return CardDownloadState(
        isDownloading = localBookHasActiveDownload(book, this),
        failed = fileId != null && fileId in failedDownloadFileIds,
        offline = isOfflineSnapshot,
        downloadFilename = localBookDownloadFilename(book, this)
    )
}

internal fun moreMenuSheetBottomPaddingPx(hostNavigationBarInsetPx: Int): Int =
    hostNavigationBarInsetPx.coerceAtLeast(0)

private val LIBRARY_JUMP_LABELS = listOf('#') + ('A'..'Z').toList()
private val TITLE_ARTICLES_BY_LANGUAGE = mapOf(
    "en" to setOf("a", "an", "the"),
    "de" to setOf("der", "die", "das", "ein", "eine"),
    "es" to setOf("el", "la", "los", "las", "un", "una", "unos", "unas"),
    "fr" to setOf("un", "une", "le", "la", "les", "des", "l'", "d'"),
    "it" to setOf("il", "lo", "la", "i", "gli", "le", "un", "uno", "una", "l'", "d'"),
    "nl" to setOf("de", "het", "een"),
    "pt" to setOf("o", "a", "os", "as", "um", "uma", "uns", "umas")
)
private val ENGLISH_TITLE_ARTICLES = TITLE_ARTICLES_BY_LANGUAGE.getValue("en")

internal fun libraryJumpLabel(value: String?, language: String? = null): Char {
    val first = libraryJumpSortKey(value, language).firstOrNull()?.uppercaseChar() ?: return '#'
    return if (first in 'A'..'Z') first else '#'
}

internal fun libraryJumpSortKey(value: String?, language: String? = null): String {
    var title = value?.trim().orEmpty()
    if (title.isEmpty()) return ""
    val languageCode = language?.trim()?.lowercase(Locale.ROOT)
        ?.substringBefore('-')?.substringBefore('_')
    val articles = TITLE_ARTICLES_BY_LANGUAGE[languageCode] ?: ENGLISH_TITLE_ARTICLES
    val lowerTitle = title.lowercase(Locale.ROOT)
    val article = articles.sortedByDescending { it.length }.firstOrNull {
        lowerTitle == it || lowerTitle.startsWith("$it ") ||
            lowerTitle.startsWith(it + "'") || lowerTitle.startsWith(it + "’")
    }
    if (article != null && lowerTitle.length > article.length) {
        title = title.drop(article.length).trimStart(' ', '\'', '’', '-', '–', ':')
    }
    return title
}

internal fun buildLibraryJumpTargets(
    displayedBooks: List<Pair<BookSummary, String?>>,
    sort: BookSortOption = BookSortOption.SERVER_DEFAULT,
    direction: SortDirection = SortDirection.ASCENDING
): List<Pair<Char, Int>> {
    val labels = displayedBooks.map { (book, seriesKey) ->
        libraryJumpLabel(libraryJumpValue(book, seriesKey, sort), book.language)
    }
    val railDirection = if (
        direction == SortDirection.DESCENDING &&
        sort in setOf(BookSortOption.TITLE, BookSortOption.AUTHOR) &&
        displayedBooks.none { it.second != null }
    ) {
        SortDirection.DESCENDING
    } else {
        SortDirection.ASCENDING
    }
    return buildAlphabetJumpTargets(labels, railDirection)
}

internal fun libraryJumpValue(
    book: BookSummary,
    seriesKey: String?,
    sort: BookSortOption = BookSortOption.SERVER_DEFAULT
): String? = when {
    seriesKey != null -> book.seriesName ?: book.title
    sort == BookSortOption.AUTHOR -> book.author
    else -> book.title
}

internal fun buildSeriesJumpTargets(
    series: List<SeriesSummary>,
    direction: SortDirection = SortDirection.ASCENDING
): List<Pair<Char, Int>> = buildAlphabetJumpTargets(
    labels = series.map { libraryJumpLabel(it.name) },
    direction = direction
)

internal fun toggledSeriesSelection(selectedIds: Set<String>, seriesId: String): Set<String> =
    if (seriesId in selectedIds) selectedIds - seriesId else selectedIds + seriesId

internal fun selectSeriesItems(
    items: List<SeriesSummary>,
    selectedIds: Set<String>
): List<SeriesSummary> = items.filter { seriesCatalogItemKey(it) in selectedIds }

internal fun buildAuthorJumpTargets(
    authors: List<AuthorSummary>
): List<Pair<Char, Int>> = buildAlphabetJumpTargets(
    labels = authors.map { libraryJumpLabel(it.name) },
    direction = SortDirection.ASCENDING
)

private fun buildAlphabetJumpTargets(
    labels: List<Char>,
    direction: SortDirection
): List<Pair<Char, Int>> {
    val railLabels = if (
        direction == SortDirection.DESCENDING
    ) {
        ('Z' downTo 'A').toList() + '#'
    } else {
        LIBRARY_JUMP_LABELS
    }
    return railLabels.mapNotNull { target ->
        labels.indexOfFirst { it == target }
            .takeIf { it >= 0 }
            ?.let { target to it }
    }
}

internal fun catalogJumpRailLabels(direction: SortDirection): List<Char> =
    if (direction == SortDirection.DESCENDING) {
        ('Z' downTo 'A').toList() + '#'
    } else {
        LIBRARY_JUMP_LABELS
    }

internal fun activeCatalogJumpLabel(
    firstVisibleItemIndex: Int,
    targets: List<Pair<Char, Int>>,
    visibleLabel: Char? = null
): Char? = targets
    .let { visibleLabel ?: it.lastOrNull { (_, index) -> index <= firstVisibleItemIndex }?.first }
    ?: targets.firstOrNull()?.first

internal fun jumpRailNeedsAutoScroll(
    activeIndex: Int,
    firstVisibleIndex: Int?,
    lastVisibleIndex: Int?
): Boolean = activeIndex >= 0 && (
    firstVisibleIndex == null ||
        lastVisibleIndex == null ||
        activeIndex < firstVisibleIndex ||
        activeIndex > lastVisibleIndex
    )

internal fun jumpRailItemNeedsAutoScroll(
    itemOffset: Int,
    itemSize: Int,
    viewportStartOffset: Int,
    viewportEndOffset: Int
): Boolean =
    itemOffset < viewportStartOffset || itemOffset + itemSize > viewportEndOffset

internal fun buildServerLibraryJumpTargets(
    buckets: List<LibraryJumpBucket>,
    itemCount: Int,
    displayedBooks: List<Pair<BookSummary, String?>> = emptyList()
): List<Pair<Char, Int>> {
    if (buckets.isEmpty() || itemCount <= 0) return emptyList()
    if (displayedBooks.size == itemCount) {
        val normalizedLabels = displayedBooks.map { (book, seriesKey) ->
            libraryJumpLabel(
                libraryJumpValue(book, seriesKey),
                book.language
            )
        }
        return LIBRARY_JUMP_LABELS.mapNotNull { target ->
            normalizedLabels.indexOfFirst { it == target }
                .takeIf { it >= 0 }
                ?.let { target to it }
        }
    }
    val indexedBuckets = buckets.mapNotNull { bucket ->
        val label = bucket.label.trim().firstOrNull()?.uppercaseChar()
            ?.takeIf { it in 'A'..'Z' }
            ?: '#'
        bucket.copy(index = bucket.index.coerceIn(0, itemCount - 1)) to label
    }
    return LIBRARY_JUMP_LABELS.mapNotNull { target ->
        indexedBuckets.firstOrNull { it.second == target }
            ?.let { target to it.first.index }
    }
}

private data class LibraryGridAnchor(
    val bookId: String,
    val seriesKey: String?
)

internal fun collapsedLibraryBooks(
    books: List<BookSummary>
): List<Pair<BookSummary, String?>> {
    return buildList<Pair<BookSummary, String?>> {
        books.groupBy { it.seriesId ?: it.seriesName }
            .forEach { (seriesKey, seriesBooks) ->
                if (seriesKey.isNullOrBlank()) {
                    addAll(seriesBooks.map { it to null })
                } else {
                    val representative = seriesBooks.minWithOrNull(
                        compareBy<BookSummary> { it.seriesIndex ?: Double.MAX_VALUE }
                            .thenBy { it.title }
                    ) ?: return@forEach
                    add(representative to seriesKey)
                }
            }
    }.sortedWith(
        compareBy<Pair<BookSummary, String?>> {
            val (book, seriesKey) = it
            libraryJumpSortKey(libraryJumpValue(book, seriesKey), book.language)
                .lowercase(Locale.ROOT)
        }
    )
}

internal fun booksDownloadableForLibrary(books: List<BookSummary>, libraryId: String?): List<BookSummary> =
    if (libraryId == null) emptyList() else books.filter { it.libraryId == libraryId && it.fileId != null }

internal fun booksDownloadableForSeries(books: List<BookSummary>): List<BookSummary> =
    books.filter { it.fileId != null }

internal fun seriesSelectableFiles(books: List<BookSummary>): List<BookSummary> =
    booksDownloadableForSeries(books).distinctBy { it.fileId }

internal fun seriesDownloadDispatchOrder(books: List<BookSummary>): List<BookSummary> =
    books.sortedWith(
        compareBy<BookSummary> { it.seriesIndex == null }
            .thenBy { it.seriesIndex ?: 0.0 }
            .thenBy { it.title.lowercase() }
            .thenBy { it.fileId.orEmpty() }
    )

internal fun seriesFileIsSelectable(book: BookSummary): Boolean =
    !book.isDownloaded || book.hasDownloadUpdate

internal fun hasSelectableBulkDownloads(books: List<BookSummary>): Boolean =
    seriesSelectableFiles(books).any(::seriesFileIsSelectable)

internal fun defaultSeriesFileSelection(books: List<BookSummary>): Set<String> =
    seriesSelectableFiles(books)
        .filter { seriesFileIsSelectable(it) }
        .mapNotNull { it.fileId }
        .toSet()

internal fun selectedSeriesFiles(books: List<BookSummary>, selectedFileIds: Set<String>): List<BookSummary> =
    seriesSelectableFiles(books).filter { seriesFileIsSelectable(it) && selectedFileIds.contains(it.fileId) }

internal fun booksWithLocalFilePathOverrides(
    books: List<BookSummary>,
    localFilePathOverrides: Map<String, String?>
): List<BookSummary> = books.map { book ->
    val fileId = book.fileId
    if (fileId != null && localFilePathOverrides.containsKey(fileId)) {
        book.copy(localPath = localFilePathOverrides[fileId])
    } else {
        book
    }
}

internal fun resolveInitialSelectedFileId(
    availableFiles: List<BookFileOption>,
    localFilePathOverrides: Map<String, String?>,
    currentFileId: String?
): String? {
    val downloaded = availableFiles.firstOrNull { option ->
        val fileId = option.fileId ?: return@firstOrNull false
        val effectiveLocalPath = if (localFilePathOverrides.containsKey(fileId)) {
            localFilePathOverrides[fileId]
        } else {
            option.localPath
        }
        !effectiveLocalPath.isNullOrBlank()
    }
    return downloaded?.fileId ?: currentFileId
}

internal fun localCopiesForBulkAction(
    books: List<BookSummary>,
    localFilePathOverrides: Map<String, String?>
): List<BookSummary> = seriesSelectableFiles(
    booksWithLocalFilePathOverrides(books, localFilePathOverrides)
)
    .filter { it.isDownloaded }

internal data class CollectionDownloadProgress(
    val progress: Float?,
    val activeCount: Int,
    val totalCount: Int
)

internal fun collectionDownloadProgress(
    fileIds: List<String>,
    downloadingFileIds: Set<String>,
    progressByFileId: Map<String, Float>,
    completedFileIds: Set<String>
): CollectionDownloadProgress? {
    val distinctFileIds = fileIds.distinct()
    val activeFileIds = distinctFileIds.filter { it in downloadingFileIds }
    if (activeFileIds.isEmpty()) return null
    val progress = if (activeFileIds.all(progressByFileId::containsKey)) {
        distinctFileIds.sumOf { fileId ->
            when {
                fileId in downloadingFileIds -> progressByFileId.getValue(fileId).toDouble()
                fileId in completedFileIds -> 1.0
                else -> 0.0
            }
        }.div(distinctFileIds.size).toFloat().coerceIn(0f, 1f)
    } else {
        null
    }
    return CollectionDownloadProgress(
        progress = progress,
        activeCount = activeFileIds.size,
        totalCount = distinctFileIds.size
    )
}

internal data class BulkDownloadFormat(
    val label: String,
    val files: List<BookSummary>
)

internal data class BulkDownloadBook(
    val key: String,
    val title: String,
    val formats: List<BulkDownloadFormat>
)

internal fun bulkDownloadBooks(candidates: List<BookSummary>): List<BulkDownloadBook> =
    candidates
        .groupBy { it.title.trim().lowercase() }
        .map { (key, books) ->
            BulkDownloadBook(
                key = key,
                title = books.first().title,
                formats = books
                    .groupBy {
                        it.format?.trim()?.trimStart('.')
                            ?.takeIf(String::isNotBlank)
                            ?: it.mediaKind.name.lowercase().replaceFirstChar { char -> char.uppercase() }
                    }
                    .map { (label, files) -> BulkDownloadFormat(label, files) }
                    .sortedBy { it.label.lowercase() }
            )
        }
        .sortedBy { it.title.lowercase() }

private data class PendingBulkDownload(
    val scopeLabel: String,
    val books: List<BookSummary>
)

internal enum class PendingCellularDownloadScope {
    GROUP,
    SINGLE_FILE
}

internal fun bulkDownloadDisplayFilename(book: BookSummary, format: String): String =
    book.filename?.takeIf(String::isNotBlank)
        ?: "${book.title}.$format"

internal fun selectedBulkDownloadCandidates(
    candidates: List<BookSummary>,
    selectedBooks: List<BookSummary>
): List<BookSummary> {
    val selectedBookIds = selectedBooks.mapTo(mutableSetOf()) { it.id }
    return candidates.filter { it.id in selectedBookIds }
}

internal data class PendingCellularDownload(
    val book: BookSummary,
    val scope: PendingCellularDownloadScope
)

internal fun routePendingCellularDownload(
    pending: PendingCellularDownload,
    onDownload: (BookSummary) -> Unit,
    onDownloadSingleFile: (BookSummary) -> Unit
) {
    when (pending.scope) {
        PendingCellularDownloadScope.GROUP -> onDownload(pending.book)
        PendingCellularDownloadScope.SINGLE_FILE -> onDownloadSingleFile(pending.book)
    }
}

internal fun bulkDownloadGroupKeys(
    books: List<BookSummary>,
    libraries: List<LibrarySummary>
): List<String> {
    val libraryNames = libraries.associate { it.id to it.name }
    return seriesSelectableFiles(books)
        .groupBy { book ->
            val library = libraryNames[book.libraryId] ?: book.libraryId
            val format = book.format?.takeIf { it.isNotBlank() }
                ?: book.mediaKind.name.lowercase().replaceFirstChar { it.uppercase() }
            "$library · $format"
        }
        .keys
        .sorted()
}

private fun localDeleteFallbackOption(book: BookSummary): BookFileOption? =
    book.fileId?.takeIf { !book.localPath.isNullOrBlank() }?.let {
        BookFileOption(book = book, filename = book.filename)
    }

internal suspend fun loadLocalDeleteFileOptions(
    candidates: List<BookSummary>,
    bookDetailLoader: suspend (BookSummary) -> BookDetailInfo?
): List<BookFileOption> {
    val loaded = mutableListOf<BookFileOption>()
    candidates.groupBy { it.id }.values.forEach { bookCandidates ->
        val candidate = bookCandidates.first()
        val detailOptions = bookDetailLoader(candidate)?.availableFiles.orEmpty()
        detailOptions.forEach { option ->
            val matchingCandidate = bookCandidates.firstOrNull { it.fileId == option.fileId }
            val localPath = option.book.localPath ?: matchingCandidate?.localPath
            if (!localPath.isNullOrBlank() && option.fileId != null) {
                loaded += option.copy(
                    book = option.book.copy(
                        localPath = localPath,
                        filename = option.filename ?: option.book.filename ?: matchingCandidate?.filename
                    )
                )
            }
        }
        bookCandidates.forEach { fallback ->
            if (loaded.none { it.fileId == fallback.fileId }) {
                localDeleteFallbackOption(fallback)?.let(loaded::add)
            }
        }
    }
    return loaded.distinctBy { it.fileId }
}

@Composable
private fun LocalFileSelectionDialog(
    candidates: List<BookSummary>,
    bookDetailLoader: suspend (BookSummary) -> BookDetailInfo?,
    onDismissRequest: () -> Unit,
    onConfirm: (List<BookSummary>) -> Unit
) {
    var options by remember(candidates) { mutableStateOf(emptyList<BookFileOption>()) }
    var loading by remember(candidates) { mutableStateOf(candidates.isNotEmpty()) }
    LaunchedEffect(candidates) {
        loading = candidates.isNotEmpty()
        options = loadLocalDeleteFileOptions(candidates, bookDetailLoader)
        loading = false
    }
    BookDetailLocalFileSelectionDialog(
        options = options,
        loading = loading,
        onDismissRequest = onDismissRequest,
        onConfirm = onConfirm
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeriesFileSelectionDialog(
    candidates: List<BookSummary>,
    bookDetailLoader: suspend (BookSummary) -> BookDetailInfo?,
    selectedFileIds: Set<String>,
    fileSizes: Map<String, Long?> = emptyMap(),
    fileSizesLoading: Boolean = false,
    onSelectedFileIdsChange: (Set<String>) -> Unit,
    onDismissRequest: () -> Unit,
    onConfirm: (List<BookSummary>) -> Unit,
    title: String? = null,
    confirmLabel: Int = R.string.common_continue
) {
    var expandedCandidates by remember(candidates) { mutableStateOf(candidates) }
    var resolvedFileSizes by remember(candidates) { mutableStateOf(emptyMap<String, Long>()) }
    var detailLoading by remember(candidates) { mutableStateOf(candidates.isNotEmpty()) }
    LaunchedEffect(candidates) {
        detailLoading = candidates.isNotEmpty()
        val expanded = candidates.toMutableList()
        val sizes = mutableMapOf<String, Long>()
        candidates
            .distinctBy { it.id }
            .forEach { candidate ->
                bookDetailLoader(candidate)?.availableFiles.orEmpty().forEach { option ->
                    val optionBook = option.book.copy(
                        filename = option.filename ?: option.book.filename
                    )
                    if (optionBook.fileId != null) {
                        expanded += optionBook
                        option.sizeBytes?.let { sizes[optionBook.fileId] = it }
                    }
                }
                val currentCandidates = expanded.distinctBy { it.fileId }
                expandedCandidates = currentCandidates
                resolvedFileSizes = sizes.toMap()
                onSelectedFileIdsChange(
                    selectedFileIds + currentCandidates
                        .filter(::seriesFileIsSelectable)
                        .mapNotNull { it.fileId }
                )
            }
        detailLoading = false
    }
    val groups = remember(expandedCandidates) { bulkDownloadBooks(expandedCandidates) }
    val selectableIds = remember(expandedCandidates) {
        expandedCandidates.filter(::seriesFileIsSelectable).mapNotNull { it.fileId }.toSet()
    }
    val selectedCount = selectedFileIds.intersect(selectableIds).size
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        modifier = Modifier.testTag("bulk-download-selection-sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                title ?: stringResource(R.string.browse_select_downloads),
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                stringResource(
                    R.string.browse_files_selected,
                    selectedCount,
                    selectableIds.size
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val selectedBooks = expandedCandidates.filter {
                seriesFileIsSelectable(it) && selectedFileIds.contains(it.fileId)
            }
            val knownSizes = selectedBooks.mapNotNull { book ->
                book.fileId?.let(resolvedFileSizes::get)
            }
            Text(
                when {
                    fileSizesLoading || detailLoading -> stringResource(R.string.browse_expected_download_size_calculating)
                    knownSizes.size == selectedBooks.size ->
                        stringResource(
                            R.string.browse_expected_download_size,
                            formatByteSize(knownSizes.sumOf { it })
                        )
                    else -> stringResource(R.string.browse_expected_download_size_unknown)
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { onSelectedFileIdsChange(selectableIds) },
                    modifier = Modifier.testTag("bulk-download-select-all")
                ) { Text(stringResource(R.string.browse_select_all)) }
                TextButton(
                    onClick = { onSelectedFileIdsChange(emptySet()) },
                    modifier = Modifier.testTag("bulk-download-clear-all")
                ) { Text(stringResource(R.string.browse_clear_all)) }
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                groups.forEach { group ->
                    item(key = "bulk-book-${group.key}") {
                        Text(
                            group.title,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(group.formats, key = { "bulk-format-${group.key}-${it.label}" }) { formatOption ->
                        val fileIds = formatOption.files.mapNotNull { it.fileId }
                        val selectable = formatOption.files.any(::seriesFileIsSelectable)
                        val checked = !selectable || fileIds.all(selectedFileIds::contains)
                        val knownSizes = formatOption.files.mapNotNull { book ->
                            book.fileId?.let(resolvedFileSizes::get)
                        }
                        val size = knownSizes.takeIf { it.size == formatOption.files.size }?.sumOf { it }
                        val filenames = formatOption.files.map {
                            bulkDownloadDisplayFilename(it, formatOption.label)
                        }
                        ListItem(
                            headlineContent = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(stringResource(R.string.browse_format_label, formatOption.label))
                                    if (size != null) {
                                        Text(formatByteSize(size))
                                    } else if (detailLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text(stringResource(R.string.browse_file_size_unavailable))
                                    }
                                }
                            },
                            supportingContent = filenames.takeIf { it.isNotEmpty() }?.let { names ->
                                {
                                    Text(names.joinToString("\n"))
                                }
                            },
                            leadingContent = {
                                Checkbox(
                                    checked = checked,
                                    enabled = selectable,
                                    onCheckedChange = { value ->
                                        onSelectedFileIdsChange(
                                            if (value) selectedFileIds + fileIds
                                            else selectedFileIds - fileIds.toSet()
                                        )
                                    }
                                )
                            },
                            modifier = Modifier
                                .padding(start = 12.dp)
                                .testTag("bulk-download-format-${group.key}-${formatOption.label}")
                        )
                    }
                }
            }
            Button(
                onClick = {
                    onConfirm(
                        seriesDownloadDispatchOrder(
                            selectedSeriesFiles(expandedCandidates, selectedFileIds)
                        )
                    )
                },
                enabled = selectedCount > 0,
                modifier = Modifier.fillMaxWidth().testTag("bulk-download-continue")
            ) { Text(stringResource(confirmLabel)) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/**
 * Shows the combined progress of [fileIds] while any of them downloads. It reads the download
 * progress itself, so a progress tick recomposes only this indicator and not the screen around it.
 */
@Composable
private fun CollectionDownloadProgressFor(
    state: BrowserState,
    fileIds: List<String>,
    completedFileIds: Set<String>,
    testTag: String,
    modifier: Modifier = Modifier
) {
    collectionDownloadProgress(
        fileIds = fileIds,
        downloadingFileIds = state.downloadingFileIds,
        progressByFileId = currentDownloadProgress(state),
        completedFileIds = completedFileIds
    )?.let { progress ->
        CollectionDownloadProgressIndicator(state = progress, modifier = modifier, testTag = testTag)
    }
}

@Composable
private fun CollectionDownloadProgressIndicator(
    state: CollectionDownloadProgress,
    modifier: Modifier = Modifier,
    testTag: String
) {
    Column(
        modifier = modifier.fillMaxWidth().testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            state.progress?.let { progress ->
                stringResource(
                    if (state.totalCount == 1) {
                        R.string.browse_downloading_file_progress
                    } else {
                        R.string.browse_downloading_files_progress
                    },
                    state.totalCount,
                    (progress * 100).toInt()
                )
            } ?: stringResource(
                if (state.totalCount == 1) {
                    R.string.browse_downloading_file
                } else {
                    R.string.browse_downloading_files
                },
                state.totalCount
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        state.progress?.let { progress ->
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth()
            )
        } ?: LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}

internal fun collapsedSeriesBookCounts(books: List<BookSummary>): Map<String, Int> = books
    .mapNotNull { book ->
        (book.seriesId ?: book.seriesName)
            ?.takeIf { it.isNotBlank() }
    }
    .groupingBy { it }
    .eachCount()

@Composable
internal fun seriesBookCountLabel(count: Int): String =
    stringResource(seriesBookCountLabelRes(count), count)

@StringRes
internal fun seriesBookCountLabelRes(count: Int): Int =
    if (count == 1) R.string.browse_book_count_one else R.string.browse_books_count

internal fun localBooksShelf(
    books: List<BookSummary>,
    libraryId: String? = null,
    limit: Int = 12
): List<BookSummary> = books
    .asSequence()
    .filter { it.isDownloaded && (libraryId == null || it.libraryId == libraryId) }
    .distinctBy { it.id }
    .sortedWith(compareBy<BookSummary> { it.title.lowercase() }.thenBy { it.id })
    .take(limit)
    .toList()

internal fun homeLocalBooksPreview(
    catalogHomeBooks: List<BookSummary>,
    downloadedBooks: List<BookSummary>?,
    libraryId: String? = null,
    limit: Int = 12
): List<BookSummary> {
    val scopedCatalog = catalogHomeBooks.filter { libraryId == null || it.libraryId == libraryId }
    fun catalogBookFor(localBook: BookSummary): BookSummary? =
        scopedCatalog.firstOrNull { catalog ->
            catalog.fileId != null && catalog.fileId == localBook.fileId
        } ?: scopedCatalog.firstOrNull { catalog -> catalog.id == localBook.id }

    val sourceBooks = when {
        downloadedBooks == null -> scopedCatalog
        libraryId == null -> downloadedBooks.map { localBook ->
            val catalogBook = catalogBookFor(localBook)
            catalogBook?.copy(
                localPath = localBook.localPath,
                updatedAtMillis = localBook.updatedAtMillis ?: catalogBook.updatedAtMillis
            ) ?: localBook
        }
        else -> downloadedBooks.mapNotNull { localBook ->
            val catalogBook = catalogBookFor(localBook) ?: return@mapNotNull null
            catalogBook.copy(
                localPath = localBook.localPath,
                updatedAtMillis = localBook.updatedAtMillis ?: catalogBook.updatedAtMillis
            )
        }
    }
    return localBooksShelf(
        books = sourceBooks,
        libraryId = libraryId,
        limit = limit
    )
}

internal fun homeFeedShelves(shelves: HomeShelfData, libraryId: String?): HomeShelfData {
    if (libraryId == null) return shelves
    fun scoped(source: Map<HomeSection, List<BookSummary>>): Map<HomeSection, List<BookSummary>> =
        source.mapValues { (_, books) -> books.filter { it.libraryId == libraryId } }
    return shelves.copy(
        booksBySection = scoped(shelves.booksBySection),
        seriesBySection = scoped(shelves.seriesBySection)
    )
}

internal fun homeFeedBooks(books: List<BookSummary>, libraryId: String?): List<BookSummary> =
    libraryId?.let { selectedId -> books.filter { it.libraryId == selectedId } } ?: books

internal fun homeSectionSourceBooks(
    state: BrowserState,
    section: HomeSection,
    serverWide: Boolean,
    downloadedLocalBooks: List<BookSummary> = emptyList(),
    usesLocalBooksAsHome: Boolean = false
): List<BookSummary> {
    if (usesLocalBooksAsHome && section == HomeSection.CURRENTLY_READING) {
        return downloadedLocalBooks
    }
    val shelves = homeFeedShelves(state.homeShelves, state.selectedLibraryId.takeUnless { serverWide })
    shelves.seriesBySection[section]?.let { return it }
    if (section in shelves.booksBySection) {
        return shelves.booksBySection[section].orEmpty()
    }
    return if (serverWide) state.homeBooks else state.books
}

internal fun aggregateHomeReadingShelf(
    state: BrowserState,
    section: HomeSection,
    localOnDeckEnabled: Boolean,
    series: Boolean = false
): List<BookSummary> {
    val shelves = state.homeShelves
    if (section in shelves.hiddenSections) return emptyList()
    val books = when (section) {
        HomeSection.ON_DECK -> {
            val enabled = state.homeShelfPreferences.effectiveOnDeckEnabled(localOnDeckEnabled, shelves.isServerProvided)
            when {
                !enabled -> emptyList()
                series -> visibleProviderOnDeckBooks(shelves.seriesBySection[section].orEmpty(), state.homeBooks)
                shelves.providesBooks(section) -> visibleProviderOnDeckBooks(shelves.booksBySection[section].orEmpty(), state.homeBooks)
                else -> generatedOnDeckBooks(state.homeBooks, enabled = true, limit = null)
            }
        }
        HomeSection.WANT_TO_READ -> if (shelves.providesBooks(section)) {
            shelves.booksBySection[section].orEmpty()
        } else wantToReadBooks(state.homeBooks, limit = null)
        else -> emptyList()
    }
    return books.distinctBy { it.libraryId to (if (series) it.seriesId ?: it.id else it.id) }
}

internal fun homeSectionCurrentStatusBooks(
    state: BrowserState,
    serverWide: Boolean
): List<BookSummary> = if (serverWide) state.homeBooks else state.books

internal fun bookAvailableFormatsForDisplay(
    book: BookSummary
): List<String> = book.availableFormats.ifEmpty {
    normalizedAvailableFormats(listOf(book.format to book.mediaKind))
}


internal data class SeriesBookNeighbors(
    val previous: BookSummary?,
    val next: BookSummary?,
    val total: Int
)

private fun booksShareSeries(current: BookSummary, candidate: BookSummary): Boolean {
    if (candidate.id == current.id) return true
    val seriesId = current.seriesId?.takeIf { it.isNotBlank() }
    val seriesName = current.seriesName?.takeIf { it.isNotBlank() }
    return when {
        seriesId != null -> candidate.seriesId == seriesId ||
            (candidate.seriesId.isNullOrBlank() && candidate.seriesName == seriesName)
        seriesName != null -> candidate.seriesName == seriesName
        else -> false
    }
}

internal fun bookDetailOtherVersions(
    current: BookSummary,
    candidates: List<BookSummary>
): List<BookSummary> {
    val seriesIndex = current.seriesIndex ?: return emptyList()
    if (current.seriesId.isNullOrBlank() && current.seriesName.isNullOrBlank()) return emptyList()
    return candidates
        .asSequence()
        .filter { candidate ->
            candidate.id != current.id &&
                booksShareSeries(current, candidate) &&
                candidate.seriesIndex == seriesIndex
        }
        .distinctBy { it.id }
        .sortedWith(
            compareBy<BookSummary> { it.title.lowercase() }
                .thenBy { it.format?.lowercase().orEmpty() }
                .thenBy { it.libraryId }
                .thenBy { it.id }
        )
        .toList()
}

private val EPUB_FAMILY_FORMATS = setOf("epub", "kepub")
private val PDF_FAMILY_FORMATS = setOf("pdf")
private val COMIC_FAMILY_FORMATS = setOf("cbz", "cbr", "cb7")
private val AUDIO_FAMILY_FORMATS = setOf(
    "mp3", "mpeg", "m4a", "m4b", "mp4", "x-m4b", "aac", "aif", "aiff", "flac", "ogg", "oga", "opus", "wav", "webm"
)

private fun formatFamilyKey(book: BookSummary): Int? {
    if (book.mediaKind != MediaKind.UNKNOWN) {
        return when (book.mediaKind) {
            MediaKind.EPUB -> 0
            MediaKind.PDF -> 1
            MediaKind.COMIC -> 2
            MediaKind.AUDIO -> 3
            MediaKind.UNKNOWN -> null
        }
    }
    val format = book.format?.lowercase()
    return when {
        format in EPUB_FAMILY_FORMATS || book.mediaKind == MediaKind.EPUB -> 0
        format in PDF_FAMILY_FORMATS || book.mediaKind == MediaKind.PDF -> 1
        format in COMIC_FAMILY_FORMATS || book.mediaKind == MediaKind.COMIC -> 2
        format in AUDIO_FAMILY_FORMATS || book.mediaKind == MediaKind.AUDIO -> 3
        else -> null
    }
}

private fun formatFamilyRank(book: BookSummary): Int = formatFamilyKey(book) ?: 4

private fun bestSeriesTarget(
    current: BookSummary,
    targets: List<BookSummary>,
    libraryOrder: List<String>
): BookSummary? {
    if (targets.size <= 1) return targets.firstOrNull()
    val tieBreak = compareBy<BookSummary> { it.title.lowercase() }.thenBy { it.id }
    val libraryRank = libraryOrder.withIndex().associate { (rank, id) -> id to rank }
    val currentFamily = formatFamilyKey(current)

    if (currentFamily != null) {
        targets
            .filter { it.libraryId == current.libraryId && formatFamilyKey(it) == currentFamily }
            .minWithOrNull(tieBreak)
            ?.let { return it }

        targets
            .filter { formatFamilyKey(it) == currentFamily }
            .minWithOrNull(
                compareBy<BookSummary> { libraryRank[it.libraryId] ?: Int.MAX_VALUE }.thenComparing(tieBreak)
            )
            ?.let { return it }
    }

    return targets.minWithOrNull(
        compareBy<BookSummary> { libraryRank[it.libraryId] ?: Int.MAX_VALUE }
            .thenBy { formatFamilyRank(it) }
            .thenComparing(tieBreak)
    )
}

internal fun seriesBookNeighbors(
    current: BookSummary,
    candidates: List<BookSummary>,
    libraryOrder: List<String> = emptyList()
): SeriesBookNeighbors {
    val seriesId = current.seriesId?.takeIf { it.isNotBlank() }
    val seriesName = current.seriesName?.takeIf { it.isNotBlank() }
    if (seriesId == null && seriesName == null) {
        return SeriesBookNeighbors(previous = null, next = null, total = 0)
    }
    val sameSeries = (candidates + current)
        .filter { candidate -> booksShareSeries(current, candidate) }
        .groupBy(BookSummary::id)
        .map { (id, versions) ->
            when {
                id == current.id && current.seriesIndex != null -> current
                id == current.id -> versions.firstOrNull { it.seriesIndex != null } ?: current
                else -> versions.firstOrNull { it.seriesIndex != null } ?: versions.first()
            }
        }
    val slots = (
        sameSeries.filter { it.seriesIndex != null }.groupBy { it.seriesIndex }.values +
            sameSeries.filter { it.seriesIndex == null }.map { listOf(it) }
        )
        .sortedWith(
            compareBy<List<BookSummary>> { it.first().seriesIndex ?: Double.MAX_VALUE }
                .thenBy { it.first().title.lowercase() }
                .thenBy { it.first().id }
        )
    val currentSlotIndex = slots.indexOfFirst { slot -> slot.any { it.id == current.id } }
    return SeriesBookNeighbors(
        previous = slots.getOrNull(currentSlotIndex - 1)?.let { bestSeriesTarget(current, it, libraryOrder) },
        next = slots.getOrNull(currentSlotIndex + 1)?.let { bestSeriesTarget(current, it, libraryOrder) },
        total = slots.size
    )
}

private const val DEFAULT_COVER_DECODE_WIDTH = 256
private const val DEFAULT_COVER_DECODE_HEIGHT = 384

private val coverBitmapCache = object : LruCache<String, Bitmap>(32 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
}
private val coverLoadLocks = Array(32) { Mutex() }

private suspend fun loadCatalogImageWithRetry(
    url: String,
    loader: suspend (String) -> ByteArray?
): ByteArray? {
    repeat(2) { attempt ->
        val loaded = runCatching { loader(url) }.getOrNull()
        if (loaded != null && loaded.isNotEmpty()) {
            return loaded
        }
        if (attempt == 0) delay(220)
    }
    return null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NativeLibraryBrowserScreen(
    state: BrowserState,
    onRefresh: () -> Unit,
    onLoadMoreLibraryBooks: () -> Unit = {},
    completeLibraryCatalogOnBrowseOpenAvailable: Boolean = false,
    onLoadCompleteLibraryOnBrowseOpen: () -> Unit = {},
    onNavigateCatalogFeed: (List<CatalogNavigationTarget>) -> Unit = {},
    onNavigateCatalogBack: () -> Unit = {},
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onNewServer: () -> Unit = {},
    serverProfilesLoader: () -> List<ServerProfile> = { emptyList() },
    onSwitchServer: (String) -> Unit = {},
    onRemoveServer: (String) -> Unit = {},
    onEditServer: (String) -> Unit = {},
    onLibrarySelected: (String) -> Unit,
    onRemoveLibrary: (String) -> Unit = {},
    searchBooks: suspend (String) -> List<BookSummary>,
    localBooksLoader: suspend () -> List<BookSummary>?,
    libraryBooksPageLoader: suspend (String, Int, BookBrowseFilter) -> LibraryBooksPage,
    recentBooksPageLoader: suspend (String, HomeSection, Int) -> LibraryBooksPage = { _, _, _ -> LibraryBooksPage() },
    cachedHomeCoverLoader: suspend (BookSummary) -> ByteArray? = { null },
    homeArtworkBooksLoader: suspend (String, Boolean) -> List<BookSummary> = { _, _ -> emptyList() },
    homeArtworkCoverLoader: suspend (BookSummary) -> ByteArray? = { null },
    coverLoader: suspend (BookSummary) -> ByteArray?,
    bookDetailLoader: suspend (BookSummary) -> BookDetailInfo?,
    cachedBookDetailLoader: suspend (BookSummary) -> BookDetailInfo? = { null },
    epubImageLibrarySourceLoader: suspend (BookSummary, Boolean) -> EpubImageLibrarySourceResult =
        { _, _ -> EpubImageLibrarySourceResult.Unavailable("") },
    onDownloadForEpubImageLibrary: (BookSummary, (BookSummary) -> Unit) -> Unit = { _, _ -> },
    sessionHistoryLoader: suspend (BookSummary) -> List<AudiobookSessionEvent> = { emptyList() },
    localReadingSessionHistoryLoader: suspend (BookSummary) -> List<LocalReadingSessionEvent> = { emptyList() },
    onSessionHistoryEntryClick: (BookSummary, Long) -> Unit = { _, _ -> },
    onClearSessionHistory: (BookSummary) -> Unit = {},
    serverReadingSessionsLoader: suspend (String) -> BookReadingSessionsResult = {
        BookReadingSessionsResult(status = ServerReadingHistoryStatus.UNSUPPORTED)
    },
    serverReadingAttemptsLoader: suspend (String) -> ReadingAttemptsResult = {
        ReadingAttemptsResult(status = ServerReadingHistoryStatus.UNSUPPORTED)
    },
    onBookUserRatingChange: suspend (BookSummary, Double?) -> BookDetailInfo?,
    onBookCawpileChange: suspend (BookSummary, CawpileRating) -> BookDetailInfo? = { _, _ -> null },
    onClearBookCawpile: suspend (BookSummary) -> BookDetailInfo? = { null },
    userRatingAvailable: Boolean = true,
    seriesDetailLoader: suspend (String) -> SeriesDetailInfo?,
    seriesCatalogLoader: suspend (SeriesCatalogFilter, Int) -> SeriesCatalogPage,
    seriesDetailLibraryLoader: suspend (String, String?) -> SeriesDetailInfo? =
        { seriesId, _ -> seriesDetailLoader(seriesId) },
    libraryBookCatalogAvailable: Boolean = true,
    libraryRecommendationsAvailable: Boolean = true,
    libraryCatalogNavigationAvailable: Boolean = false,
    homeUsesLocalBooksAsHome: Boolean = false,
    seriesCatalogAvailable: Boolean = true,
    seriesDetailAvailable: Boolean = seriesCatalogAvailable,
    smartScopesLoader: suspend () -> List<SmartScope> = { emptyList() },
    smartScopesAvailable: Boolean = true,
    collectionsLoader: suspend () -> List<BookCollection> = { emptyList() },
    collectionsAvailable: Boolean = true,
    collectionBooksPageLoader: suspend (String, Int) -> LibraryBooksPage = { _, page ->
        LibraryBooksPage(page = page)
    },
    smartScopeBooksPageLoader: suspend (Long, Int) -> LibraryBooksPage = { _, page ->
        LibraryBooksPage(page = page)
    },
    authorsCatalogLoader: suspend (String?, Int) -> AuthorCatalogPage,
    authorsAvailable: Boolean = true,
    authorBooksLoader: suspend (String, Int) -> AuthorBooksPage?,
    annotationsLoader: suspend (AnnotationsFilter, Int) -> BookAnnotationsPage,
    annotationsAvailable: Boolean = true,
    cacheSeriesCatalogLoader: (suspend (SeriesCatalogFilter, Int) -> SeriesCatalogPage?)? = null,
    cacheAuthorsCatalogLoader: (suspend (String?, Int) -> AuthorCatalogPage?)? = null,
    cacheAnnotationsLoader: (suspend (AnnotationsFilter, Int) -> BookAnnotationsPage?)? = null,
    onAnnotationSelected: (BookAnnotation) -> Unit = {},

    onUpdateAnnotation: suspend (annotation: BookAnnotation, note: String?, color: String?, style: String?) -> Boolean =
        { _, _, _, _ -> false },
    onTrashAnnotation: suspend (BookAnnotation) -> Boolean = { false },
    onRestoreAnnotation: suspend (BookAnnotation) -> Boolean = { false },
    onPurgeAnnotation: suspend (BookAnnotation) -> Boolean = { false },
    achievementsLoader: suspend () -> AchievementCatalogue,
    achievementsAvailable: Boolean = true,
    statisticsLoader: suspend () -> UserStatistics,
    readingDayDetailLoader: suspend (String) -> UserReadingDayDetail = { day ->
        UserReadingDayDetail(day, null, 0L, 0L, emptyList(), ReadingDayDetailStatus.UNSUPPORTED)
    },
    statisticsAvailable: Boolean = true,
    catalogImageLoader: suspend (String) -> ByteArray?,
    onBookOpen: (BookSummary) -> Unit,
    onContinueBook: (BookSummary) -> Unit = {},
    onPreview: (BookSummary) -> Unit,
    onDownload: (BookSummary) -> Unit,
    onDownloadSingleFile: (BookSummary) -> Unit = onDownload,
    onCancelDownload: (BookSummary) -> Unit,
    onClearFailedDownload: (BookSummary) -> Unit,
    onClearAllFailedDownloads: () -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onDeleteSingleLocalCopy: (BookSummary) -> Unit = onDeleteLocalCopy,
    onDeleteLocalCopies: (List<BookSummary>) -> Unit,
    onDismissMessage: () -> Unit,
    onRemoveFromCurrentlyReading: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    readingStatusOptions: List<BookReadStatus> = BOOK_READ_STATUS_OPTIONS,
    appPreferences: AppPreferences = AppPreferences(),
    onAppPreferencesChange: (AppPreferences) -> Unit = {},
    releaseCheckStatus: ReleaseCheckStatus = ReleaseCheckStatus.IDLE,
    onCheckForUpdates: () -> Unit = {},
    storageUsageLoader: suspend () -> StorageUsage = { StorageUsage() },
    onClearCache: suspend () -> Unit = {},
    offlineCacheAvailable: Boolean = true,
    offlineCacheStatusLoader: suspend () -> OfflineCacheStatus = { OfflineCacheStatus() },
    onStartOfflineCacheUpdate: suspend () -> Boolean = { false },
    onCancelOfflineCacheUpdate: suspend () -> Unit = {},
    onClearOfflineCache: suspend () -> Unit = {},
    onForgetSavedLoginCredentials: () -> Unit = {},
    onAddLibrarySource: (LibrarySource, String?, String?) -> Unit = { _, _, _ -> },
    librarySourceRoots: List<LibrarySource> = emptyList(),
    libraryDefinitions: List<LibraryDefinition> = emptyList(),
    onCreateLibraryDefinition: (LibraryDefinition) -> Unit = {},
    bookDetailRequest: AudioBookDetailRequest? = null,
    onBookDetailRequestConsumed: (Long) -> Unit = {},
    bottomOverlay: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    var navigation by rememberSaveable(stateSaver = NavigationStateSaver) {
        mutableStateOf(initialNavigationFor(appPreferences.defaultOpeningScreen))
    }
    val currentEntry = navigation.currentEntry
    val currentDestination = currentEntry.destination
    val sitemap = MainDestinationCatalog.sitemap
    val currentSpec = sitemap.specFor(currentDestination)
    val breadcrumbBuilder = remember(sitemap) {
        BreadcrumbPathBuilder(sitemap, MainDestinationCatalog.modalRelations)
    }
    val pendingEntrySeeds = remember { mutableMapOf<Long, BrowserEntrySeed>() }
    var entryContentLabels by rememberSaveable(stateSaver = EntryContentLabelsSaver) {
        mutableStateOf(emptyMap<Long, String>())
    }
    val browserPageStateHolder = rememberSaveableStateHolder()
    val browserScope = rememberCoroutineScope()
    var presentedTransitionTarget by remember {
        mutableStateOf(
            BrowserTransitionTarget(
                primary = navigation.activePrimary,
                entry = currentEntry,
                motion = BrowserTransitionMotion.NONE,
                sequence = 0
            )
        )
    }
    var outgoingTransitionTarget by remember { mutableStateOf<BrowserTransitionTarget?>(null) }
    var nextTransitionSequence by remember { mutableIntStateOf(0) }

    fun releaseRemovedEntryStates(removedIds: Set<Long>) {
        removedIds.forEach { removedId ->
            browserScope.launch {
                delay(ENTRY_STATE_RELEASE_DELAY_MILLIS)
                browserPageStateHolder.removeState(entrySaveableKey(NavEntryId(removedId)))
            }
        }
    }

    fun installNavigation(
        next: NavigationState,
        motion: BrowserTransitionMotion = BrowserTransitionMotion.NONE
    ) {
        if (next == navigation) return
        val previousIds = navigation.stacks.values.flatten().map { it.id.value }.toSet()
        val remainingIds = next.stacks.values.flatten().map { it.id.value }.toSet()
        val orphanedSeedIds = pendingEntrySeeds.keys - remainingIds
        orphanedSeedIds.forEach(pendingEntrySeeds::remove)
        val orphanedLabelIds = entryContentLabels.keys - remainingIds
        if (orphanedLabelIds.isNotEmpty()) {
            entryContentLabels = entryContentLabels - orphanedLabelIds
        }
        val removedIds = previousIds - remainingIds
        if (removedIds.isNotEmpty()) releaseRemovedEntryStates(removedIds)
        val nextSequence = nextTransitionSequence + 1
        val nextTarget = BrowserTransitionTarget(
            primary = next.activePrimary,
            entry = next.currentEntry,
            motion = motion,
            sequence = nextSequence
        )
        val previousTarget = presentedTransitionTarget
        nextTransitionSequence = nextSequence
        outgoingTransitionTarget =
            if (motion == BrowserTransitionMotion.NONE ||
                previousTarget.entry.id == nextTarget.entry.id
            ) {
                null
            } else {
                previousTarget
            }
        presentedTransitionTarget = nextTarget
        navigation = next
    }

    LaunchedEffect(
        seriesCatalogAvailable,
        seriesDetailAvailable,
        authorsAvailable,
        annotationsAvailable,
        statisticsAvailable,
        achievementsAvailable,
        navigation
    ) {
        installNavigation(
            navigation.sanitizedForCapabilities(
                seriesCatalogAvailable = seriesCatalogAvailable,
                seriesDetailAvailable = seriesDetailAvailable,
                authorsAvailable = authorsAvailable,
                annotationsAvailable = annotationsAvailable,
                statisticsAvailable = statisticsAvailable,
                achievementsAvailable = achievementsAvailable
            )
        )
    }

    val homeBannerCache = remember(state.serverUrl, state.profileId) { HomeBannerCache() }
    var showHomeLibraryPicker by rememberSaveable { mutableStateOf(false) }
    var showLibraryPicker by rememberSaveable { mutableStateOf(false) }
    var pendingLibrarySelectionId by remember { mutableStateOf<String?>(null) }
    var collectionEntries by remember(state.serverUrl, state.profileId) {
        mutableStateOf<List<BookCollection>>(emptyList())
    }
    var collectionEntriesFetchedAtMillis by remember(state.serverUrl, state.profileId) {
        mutableStateOf(0L)
    }
    val navigationScope =
        "${state.serverUrl}\u0000${state.profileId.orEmpty()}\u0000${state.sessionGeneration}"
    var navigationScopeKey by rememberSaveable { mutableStateOf(navigationScope) }
    LaunchedEffect(navigationScope) {
        if (navigationScopeKey != navigationScope) {
            navigationScopeKey = navigationScope
            val nextNavigation = navigation.closeModals(sitemap)
            pendingEntrySeeds.clear()
            entryContentLabels = emptyMap()
            installNavigation(nextNavigation)
            showHomeLibraryPicker = false
            showLibraryPicker = false
            pendingLibrarySelectionId = null
        }
    }
    var pendingCellularDownload by remember { mutableStateOf<PendingCellularDownload?>(null) }
    var pendingCellularBulkDownload by remember { mutableStateOf<PendingBulkDownload?>(null) }
    var showCellularDownloadBlocked by remember { mutableStateOf(false) }
    var pendingLocalDelete by remember { mutableStateOf<BookSummary?>(null) }
    var pendingSingleLocalDelete by remember { mutableStateOf(false) }
    var localDeletePickerCandidates by remember { mutableStateOf<List<BookSummary>?>(null) }
    var pendingLocalFileDeletes by remember { mutableStateOf<List<BookSummary>?>(null) }
    var showChangeServerEditor by rememberSaveable { mutableStateOf(false) }
    var showLibrarySourceAdd by rememberSaveable { mutableStateOf(false) }
    var showLibraryDefinitionAdd by rememberSaveable { mutableStateOf(false) }
    var pendingLibraryRemovalId by remember { mutableStateOf<String?>(null) }

    var serverProfilesRevision by rememberSaveable { mutableIntStateOf(0) }
    var pendingServerRemoval by remember { mutableStateOf<ServerProfile?>(null) }
    val configuredServerProfiles = remember(state.serverUrl, serverProfilesRevision) { serverProfilesLoader() }
    val activeServerProfile = configuredServerProfiles.firstOrNull { it.id == state.profileId }
    val libraryCreationRootBinding = remember(activeServerProfile, librarySourceRoots) {
        libraryDefinitionRootBinding(
            activeProfile = activeServerProfile,
            registeredRoots = librarySourceRoots
        )
    }

    fun setEntryContentLabel(entryId: NavEntryId, label: String) {
        if (label.isBlank()) return
        val stillInHistory = navigation.stacks.values.any { entries ->
            entries.any { entry -> entry.id == entryId }
        }
        // An exiting entry stays composed during its transition. Do not let a late loader callback
        // restore a label after the entry has already been removed from navigation history.
        if (stillInHistory) {
            entryContentLabels = entryContentLabels + (entryId.value to label)
        }
    }

    fun contentLabelFor(entry: NavEntry): String? {
        entryContentLabels[entry.id.value]?.takeIf(String::isNotBlank)?.let { return it }
        val seed = pendingEntrySeeds[entry.id.value]
        return when (val destination = entry.destination) {
            is BookDetailDestination -> {
                val snapshot = (seed as? BrowserEntrySeed.Book)?.snapshot
                resolveSelectedBook(listOf(state.books, state.homeBooks), snapshot)?.title
                    ?.takeIf(String::isNotBlank)
                    ?: (state.books + state.homeBooks).firstOrNull { book ->
                        book.libraryId == destination.libraryId &&
                            book.id == destination.bookId &&
                            (destination.fileId == null || book.fileId == destination.fileId)
                    }?.title?.takeIf(String::isNotBlank)
            }
            is SeriesDetailDestination -> (seed as? BrowserEntrySeed.Series)?.name
                ?.takeIf(String::isNotBlank)
                ?: (state.books + state.homeBooks).firstOrNull { book ->
                    book.seriesId == destination.seriesKey || book.seriesName == destination.seriesKey
                }?.seriesName?.takeIf(String::isNotBlank)
            is AuthorDetailDestination -> (seed as? BrowserEntrySeed.Author)?.author?.name
                ?.takeIf(String::isNotBlank)
            is CollectionDetailDestination -> (seed as? BrowserEntrySeed.Collection)?.collection?.name
                ?.takeIf(String::isNotBlank)
                ?: collectionEntries.firstOrNull { collection ->
                    collection.kind == destination.collectionKind &&
                        collection.id == destination.collectionId
                }?.name?.takeIf(String::isNotBlank)
            else -> null
        }
    }

    fun navigateTo(destination: AppDestination, seed: BrowserEntrySeed? = null): NavEntryId {
        val next = navigation.navigate(destination)
        if (seed != null) pendingEntrySeeds[next.currentEntry.id.value] = seed
        installNavigation(next, BrowserTransitionMotion.FORWARD)
        return next.currentEntry.id
    }

    fun replaceTop(
        destination: AppDestination,
        seed: BrowserEntrySeed? = null,
        direction: Int = 1
    ): NavEntryId {
        val next = if (navigation.canPop) {
            navigation.replaceTop(destination)
        } else {
            navigation.navigate(destination)
        }
        if (seed != null) pendingEntrySeeds[next.currentEntry.id.value] = seed
        installNavigation(
            next,
            if (direction < 0) BrowserTransitionMotion.REVERSE else BrowserTransitionMotion.FORWARD
        )
        return next.currentEntry.id
    }

    fun selectPrimary(root: PrimaryRoot) {
        val next = navigation.selectPrimary(root)
        if (next == navigation) return
        installNavigation(
            next,
            if (next.activePrimary != navigation.activePrimary) {
                BrowserTransitionMotion.PRIMARY
            } else {
                BrowserTransitionMotion.BACK
            }
        )
    }

    fun openBook(
        book: BookSummary,
        replaceCurrent: Boolean = false,
        direction: Int = 1,
        openSessionHistory: Boolean = false
    ) {
        val destination = BookDetailDestination(
            libraryId = book.libraryId,
            bookId = book.id,
            fileId = book.fileId
        )
        val seed = BrowserEntrySeed.Book(
            snapshot = bookSelectionSnapshot(book),
            openSessionHistory = openSessionHistory
        )
        if (replaceCurrent) {
            replaceTop(destination, seed, direction)
        } else {
            navigateTo(destination, seed)
        }
    }

    fun openSeries(seriesKey: String, seriesName: String? = null, libraryId: String? = null) {
        if (!seriesDetailAvailable) return
        navigateTo(SeriesDetailDestination(seriesKey, libraryId), BrowserEntrySeed.Series(seriesName))
    }

    fun openSeriesByKey(seriesKey: String) {
        if (!seriesDetailAvailable) return
        val fallbackName = seriesKey.removePrefix("name:").takeIf {
            seriesKey.startsWith("name:")
        }
        val matchedBook = (state.books + state.homeBooks + state.homeShelves.booksBySection.values.flatten())
            .firstOrNull { book ->
                book.seriesId == seriesKey ||
                    book.seriesName == seriesKey ||
                    book.seriesName == fallbackName
            }
        openSeries(
            seriesKey = seriesKey,
            seriesName = matchedBook?.seriesName ?: fallbackName,
            libraryId = matchedBook?.libraryId ?: state.selectedLibraryId
        )
    }

    fun openAuthor(author: AuthorSummary) {
        navigateTo(AuthorDetailDestination(author.id), BrowserEntrySeed.Author(author))
    }

    fun openCollection(collection: BookCollection) {
        navigateTo(
            CollectionDetailDestination(collection.kind, collection.id),
            BrowserEntrySeed.Collection(collection)
        )
    }

    fun openHomeSection(section: HomeSection, libraryId: String? = null) {
        navigateTo(HomeSectionDestination(section, libraryId))
    }

    LaunchedEffect(bookDetailRequest?.sequence) {
        val request = bookDetailRequest ?: return@LaunchedEffect
        openBook(request.book, openSessionHistory = request.openSessionHistory)
        onBookDetailRequestConsumed(request.sequence)
    }
    val requestDownload: (BookSummary) -> Unit = { book ->
        when (
            cellularDownloadDecision(
                policy = appPreferences.cellularDownloadPolicy,
                isCellularOrMetered = context.isActiveCellularOrMeteredNetwork()
            )
        ) {
            CellularDownloadDecision.START -> onDownload(book)
            CellularDownloadDecision.ASK -> pendingCellularDownload = PendingCellularDownload(
                book = book,
                scope = PendingCellularDownloadScope.GROUP
            )
            CellularDownloadDecision.BLOCK -> showCellularDownloadBlocked = true
        }
    }
    val requestSingleFileDownload: (BookSummary) -> Unit = { book ->
        when (
            cellularDownloadDecision(
                policy = appPreferences.cellularDownloadPolicy,
                isCellularOrMetered = context.isActiveCellularOrMeteredNetwork()
            )
        ) {
            CellularDownloadDecision.START -> onDownloadSingleFile(book)
            CellularDownloadDecision.ASK -> pendingCellularDownload = PendingCellularDownload(
                book = book,
                scope = PendingCellularDownloadScope.SINGLE_FILE
            )
            CellularDownloadDecision.BLOCK -> showCellularDownloadBlocked = true
        }
    }
    val requestBulkDownload: (String, List<BookSummary>) -> Unit = { scopeLabel, books ->
        val frozen = seriesSelectableFiles(books)
        if (frozen.isNotEmpty()) {
            when (
                cellularDownloadDecision(
                    policy = appPreferences.cellularDownloadPolicy,
                    isCellularOrMetered = context.isActiveCellularOrMeteredNetwork()
                )
            ) {
                CellularDownloadDecision.START -> frozen.forEach(onDownload)
                CellularDownloadDecision.ASK -> {
                    pendingCellularBulkDownload = PendingBulkDownload(scopeLabel, frozen)
                }
                CellularDownloadDecision.BLOCK -> showCellularDownloadBlocked = true
            }
        }
    }
    val requestLocalDeleteCopies: (List<BookSummary>) -> Unit = { books ->
        if (books.isNotEmpty()) localDeletePickerCandidates = books
    }
    val requestLocalDelete: (BookSummary) -> Unit = { book ->
        requestLocalDeleteCopies(listOf(book))
    }
    val requestSingleLocalDelete: (BookSummary) -> Unit = { book ->
        requestLocalDeleteCopies(listOf(book))
    }
    val sessionActionLabel = if (state.isOfflineSnapshot) {
        stringResource(R.string.common_sign_in)
    } else {
        stringResource(R.string.browse_log_out)
    }
    val openCollections: () -> Unit = { navigateTo(CollectionsDestination) }
    val openSeriesCatalog: () -> Unit = { navigateTo(SeriesCatalogDestination("series:all")) }
    val openAuthorsCatalog: () -> Unit = { navigateTo(AuthorsCatalogDestination) }
    val openAnnotations: () -> Unit = { navigateTo(AnnotationsDestination) }
    val openLocalBooks: () -> Unit = { navigateTo(DownloadsDestination()) }
    val openStatistics: () -> Unit = { navigateTo(StatisticsDestination) }
    val openAchievements: () -> Unit = { navigateTo(AchievementsDestination) }
    val openOptions: () -> Unit = { navigateTo(OptionsDestination) }
    val openAbout: () -> Unit = { navigateTo(AboutDestination) }
    val openFaq = {
        context.startActivity(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://github.com/van-geaux/lagrange-reader/wiki/FAQ")
            )
        )
    }
    val openChangeServerEditor = {
        showChangeServerEditor = true
    }
    val performSessionAction = {
        if (state.isOfflineSnapshot) onSignIn() else onSignOut()
    }
    // Server loss-friendly mode keeps the account while offline; this is the deliberate sign-out.
    val offlineSignOut: (() -> Unit)? = if (state.offersSignOutWhileOffline()) onSignOut else null
    val selectedLibraryName = state.libraries
        .firstOrNull { it.id == state.selectedLibraryId }
        ?.name
        ?: stringResource(R.string.browse_library)
    val catalogPathBackAvailable =
        currentDestination is LibrariesDestination && state.catalogNavigationStack.isNotEmpty()
    val canNavigateBack = navigation.canPop || catalogPathBackAvailable

    fun navigateBack() {
        when {
            showHomeLibraryPicker -> showHomeLibraryPicker = false
            showLibraryPicker -> showLibraryPicker = false
            navigation.canPop -> {
                val popped = navigation.pop() ?: navigation
                installNavigation(popped, BrowserTransitionMotion.BACK)
            }
            catalogPathBackAvailable -> onNavigateCatalogBack()
        }
    }
    val browserBackAction: (() -> Unit)? = if (canNavigateBack) {
        { navigateBack() }
    } else {
        null
    }
    BackHandler(enabled = showHomeLibraryPicker || showLibraryPicker || canNavigateBack) {
        navigateBack()
    }

    val contentLabelProvider = ModalContentLabelProvider(::contentLabelFor)
    val breadcrumbPath = breadcrumbBuilder.build(navigation, contentLabelProvider)
    val pageChainNodes = breadcrumbPath.nodes.takeWhile {
        it is BreadcrumbNode.Primary || it is BreadcrumbNode.Page
    }
    val lastPageIsLibraries = when (val lastPage = pageChainNodes.lastOrNull()) {
        is BreadcrumbNode.Primary -> lastPage.primary == PrimaryRoot.LIBRARIES
        is BreadcrumbNode.Page -> lastPage.destination is LibrariesDestination
        else -> currentDestination is LibrariesDestination
    }
    val includeCatalogPath =
        lastPageIsLibraries && state.catalogNavigationStack.isNotEmpty()
    val breadcrumbTexts = buildList {
        if (breadcrumbPath.nodes.isEmpty() && includeCatalogPath) {
            add(navigationText("library"))
            state.catalogNavigationStack.forEach { target -> add(target.title) }
        } else {
            breadcrumbPath.nodes.forEach { node ->
                val text = when (node) {
                    is BreadcrumbNode.Primary -> navigationText(node.titleKey)
                    is BreadcrumbNode.Page -> navigationText(
                        key = node.titleKey,
                        destination = node.destination
                    )
                    is BreadcrumbNode.ModalTag -> navigationText(node.tagKey)
                    is BreadcrumbNode.ModalContent -> node.label ?: navigationText(
                        key = node.fallbackTitleKey,
                        destination = node.destination
                    )
                }
                add(text)
                val isLibraryPageNode =
                    (node is BreadcrumbNode.Primary &&
                        node.primary == PrimaryRoot.LIBRARIES) ||
                        (node is BreadcrumbNode.Page &&
                            node.destination is LibrariesDestination)
                if (includeCatalogPath && isLibraryPageNode) {
                    state.catalogNavigationStack.forEach { target -> add(target.title) }
                }
            }
        }
    }.fold(mutableListOf<String>()) { result, text ->
        if (result.lastOrNull() != text) result += text
        result
    }
    val currentPageTitle = if (catalogPathBackAvailable) {
        state.catalogNavigationStack.last().title
    } else if (currentSpec.kind == PresentationKind.MODAL) {
        contentLabelFor(currentEntry) ?: navigationText(
            key = currentSpec.titleKeyFor(currentDestination),
            destination = currentDestination
        )
    } else {
        navigationText(
            key = currentSpec.titleKeyFor(currentDestination),
            destination = currentDestination
        )
    }
    val browserBreadcrumbParent = breadcrumbTexts
        .let { labels ->
            if (labels.lastOrNull() == currentPageTitle) labels.dropLast(1) else labels
        }
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" › ")

    pendingLibraryRemovalId?.let { libraryId ->
        val libraryName = state.libraries.firstOrNull { it.id == libraryId }?.name.orEmpty()
        AlertDialog(
            onDismissRequest = { pendingLibraryRemovalId = null },
            title = { Text(stringResource(R.string.library_source_remove_library_title)) },
            text = { Text(stringResource(R.string.library_source_remove_library_message, libraryName)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingLibraryRemovalId = null
                    onRemoveLibrary(libraryId)
                }) { Text(stringResource(R.string.library_source_remove_library)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingLibraryRemovalId = null }) {
                    Text(stringResource(R.string.library_source_cancel))
                }
            }
        )
    }

    pendingCellularDownload?.let { pending ->
        val book = pending.book
        val isUpdate = book.hasDownloadUpdate
        AlertDialog(
            onDismissRequest = { pendingCellularDownload = null },
            title = {
                Text(
                    if (isUpdate) {
                        stringResource(R.string.browse_update_over_cellular_title)
                    } else {
                        stringResource(R.string.browse_download_over_cellular_title)
                    }
                )
            },
            text = {
                val actionLabel = stringResource(
                    if (isUpdate) R.string.browse_updating else R.string.browse_downloading
                )
                Text(
                    stringResource(
                        R.string.browse_cellular_message,
                        actionLabel,
                        book.title
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingCellularDownload = null
                    routePendingCellularDownload(
                        pending = pending,
                        onDownload = onDownload,
                        onDownloadSingleFile = onDownloadSingleFile
                    )
                }) {
                    Text(
                        if (isUpdate) {
                            stringResource(R.string.browse_update_local)
                        } else {
                            stringResource(R.string.browse_download)
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCellularDownload = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
    pendingCellularBulkDownload?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingCellularBulkDownload = null },
            title = { Text(stringResource(R.string.browse_download_over_cellular_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.browse_cellular_bulk_message,
                        pending.books.size,
                        pending.scopeLabel
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingCellularBulkDownload = null
                        pending.books.forEach(onDownload)
                    },
                    modifier = Modifier.testTag("confirm-bulk-cellular-download")
                ) { Text(stringResource(R.string.browse_download)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingCellularBulkDownload = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
    if (showCellularDownloadBlocked) {
        AlertDialog(
            onDismissRequest = { showCellularDownloadBlocked = false },
            title = { Text(stringResource(R.string.browse_cellular_disabled)) },
            text = { Text(stringResource(R.string.browse_cellular_disabled_summary)) },
            confirmButton = {
                TextButton(onClick = { showCellularDownloadBlocked = false }) { Text(stringResource(R.string.browse_ok)) }
            }
        )
    }
    localDeletePickerCandidates?.let { candidates ->
        LocalFileSelectionDialog(
            candidates = candidates,
            bookDetailLoader = bookDetailLoader,
            onDismissRequest = { localDeletePickerCandidates = null },
            onConfirm = { selectedBooks ->
                localDeletePickerCandidates = null
                if (selectedBooks.isEmpty()) return@LocalFileSelectionDialog
                if (appPreferences.confirmDeleteLocalCopy) {
                    pendingLocalFileDeletes = selectedBooks
                } else {
                    onDeleteLocalCopies(selectedBooks)
                }
            }
        )
    }
    pendingLocalFileDeletes?.let { books ->
        AlertDialog(
            onDismissRequest = { pendingLocalFileDeletes = null },
            title = {
                Text(
                    if (books.size == 1) {
                        stringResource(R.string.browse_delete_local_copy_title)
                    } else {
                        stringResource(R.string.browse_delete_local_copies_title, books.size)
                    }
                )
            },
            text = {
                Text(
                    stringResource(
                        if (books.size == 1) {
                            R.string.browse_delete_file_full_message
                        } else {
                            R.string.browse_delete_files_full_message
                        }
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingLocalFileDeletes = null
                        onDeleteLocalCopies(books)
                    },
                    modifier = Modifier.testTag("confirm-delete-local-copy")
                ) { Text(stringResource(R.string.browse_delete_local)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingLocalFileDeletes = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
    if (showChangeServerEditor) {
        AlertDialog(
            onDismissRequest = { showChangeServerEditor = false },
            title = { Text(stringResource(R.string.common_change_server)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.browse_choose_server))
                    OutlinedButton(
                        onClick = {
                            showChangeServerEditor = false
                            showLibrarySourceAdd = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.library_source_add_action)) }
                    Button(
                        onClick = {
                            showChangeServerEditor = false
                            onNewServer()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.browse_new_server)) }
                    LazyColumn(
                        modifier = Modifier
                            .heightIn(max = 320.dp)
                            .testTag("change-server-list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(configuredServerProfiles, key = { it.id }) { profile ->
                            val isCurrent = profile.id == state.profileId
                            ConfiguredServerCard(
                                profile = profile,
                                isCurrent = isCurrent,
                                enabled = !isCurrent,
                                onClick = {
                                    showChangeServerEditor = false
                                    onSwitchServer(profile.id)
                                },
                                onRemove = { pendingServerRemoval = profile },
                                onEdit = if (
                                    profile.providerId != PROVIDER_LIBRARY_SOURCE &&
                                        profile.providerId != PROVIDER_WEBDAV
                                ) {
                                    {
                                        showChangeServerEditor = false
                                        onEditServer(profile.id)
                                    }
                                } else null
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showChangeServerEditor = false }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
    if (showLibrarySourceAdd) {
        AlertDialog(
            onDismissRequest = { showLibrarySourceAdd = false },
            title = { Text(stringResource(R.string.library_source_add_title)) },
            text = {
                LibrarySourceAddMenu(
                    modifier = Modifier.fillMaxWidth(),
                    onDismiss = { showLibrarySourceAdd = false },
                    onSourceAdded = { source, username, password ->
                        onAddLibrarySource(source, username, password)
                        showLibrarySourceAdd = false
                        serverProfilesRevision += 1
                    }
                )
            },
            confirmButton = {}
        )
    }
    if (showLibraryDefinitionAdd) {
        AlertDialog(
            onDismissRequest = { showLibraryDefinitionAdd = false },
            title = { Text(stringResource(R.string.library_source_create_library)) },
            text = {
                LibraryDefinitionAddMenu(
                    roots = libraryCreationRootBinding.roots,
                    modifier = Modifier.fillMaxWidth(),
                    onDismiss = { showLibraryDefinitionAdd = false },
                    onCreated = { library ->
                        onCreateLibraryDefinition(library)
                        showLibraryDefinitionAdd = false
                        serverProfilesRevision += 1
                    }
                )
            },
            confirmButton = {}
        )
    }
    pendingServerRemoval?.let { profile ->
        AlertDialog(
            onDismissRequest = { pendingServerRemoval = null },
            title = { Text(stringResource(R.string.browse_remove_server_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.browse_remove_server_message,
                        profile.displayName
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingServerRemoval = null
                        onRemoveServer(profile.id)
                        serverProfilesRevision += 1
                    },
                    modifier = Modifier.testTag("confirm-remove-server")
                ) { Text(stringResource(R.string.browse_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingServerRemoval = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }

    val showBrowserBottomNavigation =
        currentDestination !is AuthorDetailDestination &&
            currentDestination !is GenreBooksDestination &&
            currentDestination !is SeriesGenreListDestination
    val downloadActivity = remember(
        state.downloadingFileIds,
        state.queuedDownloadFileIds,
        state.failedDownloadFileIds,
        state.permissionDeniedDownloadFileIds
    ) {
        downloadActivitySummary(state)
    }
    val configuration = LocalConfiguration.current
    val subpageSlideDurationMillis = remember(configuration.screenWidthDp) {
        resolveSubpageSlideDurationMillis(configuration.screenWidthDp)
    }
    val tabletLayoutEnabled = TabletLayout.state.enabled
    val openHome = {
        showHomeLibraryPicker = false
        showLibraryPicker = false
        selectPrimary(PrimaryRoot.HOME)
    }
    val openSpecificLibrary: (String) -> Unit = { libraryId ->
        showHomeLibraryPicker = false
        showLibraryPicker = false
        pendingLibrarySelectionId = libraryId
        selectPrimary(PrimaryRoot.LIBRARIES)
    }
    val openLibraries: () -> Unit = {
        showHomeLibraryPicker = false
        pendingLibrarySelectionId = null
        showLibraryPicker = state.selectedLibraryId == null && libraryIdToOpenOnLibraryScreen(state) == null
        selectPrimary(PrimaryRoot.LIBRARIES)
    }
    LaunchedEffect(
        currentDestination,
        state.catalogRootTargetId,
        state.activeCatalogTargetId,
        state.catalogNavigationStack,
        state.selectedLibraryId,
        state.libraries,
        pendingLibrarySelectionId
    ) {
        if (currentDestination != LibrariesDestination) {
            pendingLibrarySelectionId = null
            return@LaunchedEffect
        }
        val requestedLibraryId = pendingLibrarySelectionId
        if (requestedLibraryId != null && requestedLibraryId == state.selectedLibraryId) {
            pendingLibrarySelectionId = null
            return@LaunchedEffect
        }
        val libraryIdToOpen = libraryIdToOpenForDestination(
            destination = currentDestination,
            state = state,
            requestedLibraryId = requestedLibraryId
        )
        if (libraryIdToOpen != null) {
            showLibraryPicker = false
            onLibrarySelected(libraryIdToOpen)
        } else if (requestedLibraryId != null && state.libraries.none { it.id == requestedLibraryId }) {
            pendingLibrarySelectionId = null
        }
    }
    val openSearch = {
        showHomeLibraryPicker = false
        showLibraryPicker = false
        selectPrimary(PrimaryRoot.SEARCH)
    }
    val openMy = {
        showHomeLibraryPicker = false
        showLibraryPicker = false
        selectPrimary(PrimaryRoot.ME)
    }
    val navigationMotionDisabled = LocalNavigationMotionDisabled.current
    val cacheWarmupScope = "${state.serverUrl}\u0000${state.profileId.orEmpty()}\u0000${state.sessionGeneration}"
    val cacheWarmupRevision = state.catalogRefreshedAtMillis ?: 0L
    val loadSeriesForCache: suspend (SeriesCatalogFilter, Int) -> SeriesCatalogPage? =
        cacheSeriesCatalogLoader ?: { filter, page -> seriesCatalogLoader(filter, page) }
    val loadAuthorsForCache: suspend (String?, Int) -> AuthorCatalogPage? =
        cacheAuthorsCatalogLoader ?: { query, page -> authorsCatalogLoader(query, page) }
    val loadAnnotationsForCache: suspend (AnnotationsFilter, Int) -> BookAnnotationsPage? =
        cacheAnnotationsLoader ?: { filter, page -> annotationsLoader(filter, page) }
    val foregroundCacheLoads by UiCacheForegroundLoads.activeCount.collectAsState()
    val foregroundCacheLoading = foregroundCacheLoads > 0
    LaunchedEffect(
        cacheWarmupScope,
        cacheWarmupRevision,
        state.isRefreshing,
        state.isCatalogSyncing,
        state.isLoadingBooks,
        state.isLoadingLibraries,
        state.isOfflineSnapshot,
        foregroundCacheLoading,
        state.downloadingFileIds.isEmpty(),
        state.queuedDownloadFileIds.isEmpty(),
        appPreferences.lockedSeriesFilters,
        seriesCatalogAvailable,
        authorsAvailable,
        annotationsAvailable,
        collectionsAvailable,
        smartScopesAvailable,
        statisticsAvailable,
        achievementsAvailable
    ) {
        if (!shouldRunUiCacheWarmup(state, foregroundCacheLoads)) {
            return@LaunchedEffect
        }
        delay(UI_CACHE_WARMUP_START_DELAY_MILLIS)
        val tasks = buildList<suspend () -> Unit> {
            add {
                localBooksShelfCache.load(
                    key = localBooksShelfKey(state),
                    reload = false,
                    loader = localBooksLoader
                )
            }
            if (seriesCatalogAvailable) {
                add {
                    val filter = appPreferences.lockedSeriesFilters["series:all"]
                        ?.let(::seriesCatalogFilterFromStorage)
                        ?: SeriesCatalogFilter()
                    val key = SeriesCatalogUiCacheKey(
                        serverUrl = state.serverUrl,
                        profileId = state.profileId,
                        sessionGeneration = state.sessionGeneration,
                        persistenceKey = "series:all",
                        filter = filter,
                        loadAllPages = false,
                        cacheRevision = cacheWarmupRevision
                    )
                    if (seriesCatalogUiCache.get(key) == null) {
                        loadSeriesForCache(filter, 0)?.let { page ->
                            seriesCatalogUiCache.put(key, page)
                        }
                    }
                }
            }
            if (authorsAvailable) {
                add {
                    val key = AuthorsCatalogUiCacheKey(cacheWarmupScope, null, cacheWarmupRevision)
                    if (authorsCatalogUiCache.get(key) == null) {
                        // One page is enough to guarantee a first frame without a skeleton;
                        // the open screen still performs its normal full refresh in the background.
                        loadAuthorsForCache(null, 0)?.let { catalog ->
                            val sorted = withContext(Dispatchers.Default) {
                                catalog.items.sortedWith(
                                    compareBy<AuthorSummary> { it.name.trim().lowercase() }.thenBy { it.id }
                                )
                            }
                            authorsCatalogUiCache.put(
                                key,
                                catalog.copy(items = sorted, total = catalog.total ?: sorted.size)
                            )
                        }
                    }
                }
            }
            if (annotationsAvailable) {
                add {
                    preloadAnnotationsScreenCache(
                        loadAnnotationsForCache,
                        cacheWarmupScope,
                        cacheWarmupRevision
                    )
                }
            }
            if (statisticsAvailable) {
                add {
                    preloadStatisticsScreenCache(
                        statisticsLoader,
                        cacheWarmupScope,
                        cacheWarmupRevision
                    )
                }
            }
            if (achievementsAvailable) {
                add {
                    preloadAchievementsScreenCache(
                        achievementsLoader,
                        cacheWarmupScope,
                        cacheWarmupRevision
                    )
                }
            }
            if (collectionsAvailable || smartScopesAvailable) {
                add {
                    val key = CollectionsCatalogUiCacheKey(cacheWarmupScope, cacheWarmupRevision)
                    if (collectionsCatalogUiCache.get(key) == null) {
                        val loaded = loadCollectionsCatalogEntries(
                            collectionsAvailable = collectionsAvailable,
                            collectionsLoader = collectionsLoader,
                            smartScopesAvailable = smartScopesAvailable,
                            smartScopesLoader = smartScopesLoader,
                            collectionBooksPageLoader = collectionBooksPageLoader,
                            smartScopeBooksPageLoader = smartScopeBooksPageLoader,
                            enrichCounts = false
                        )
                        if (loaded.errors.isEmpty()) {
                            collectionsCatalogUiCache.put(
                                key,
                                CollectionsCatalogUiCacheValue(
                                    entries = loaded.entries,
                                    fetchedAtElapsedMillis = SystemClock.elapsedRealtime().takeIf {
                                        loaded.entries.all { entry -> entry.bookCount != null }
                                    } ?: 0L
                                )
                            )
                        }
                    }
                }
            }
        }
        runUiCacheWarmup(tasks)
    }

    @Composable
    fun RenderBrowserEntry(entry: NavEntry, contentPadding: PaddingValues) {
        val destination = entry.destination
        val seed = pendingEntrySeeds[entry.id.value]
        browserPageStateHolder.SaveableStateProvider(entrySaveableKey(entry.id)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .testTag("browser_page_${browserDestinationTestId(destination)}")
            ) {
                when (destination) {
                    HomeDestination -> {
                        val homeListState = rememberLazyListState()
                        if (showHomeLibraryPicker) {
                            LibraryPickerScreen(
                                state = state,
                                modifier = Modifier.padding(contentPadding),
                                onLibrarySelected = { id ->
                                    openSpecificLibrary(id)
                                }
                            )
                        } else if (
                            appPreferences.paginatedHomeFeeds &&
                            !homeUsesLocalBooksAsHome
                        ) {
                            PagedHomeFeed(
                                state = state,
                                modifier = Modifier.padding(contentPadding),
                                appPreferences = appPreferences,
                                recentBooksPageLoader = recentBooksPageLoader,
                                seriesCatalogLoader = seriesCatalogLoader,
                                catalogImageLoader = catalogImageLoader,
                                coverLoader = coverLoader,
                                onBookSelected = { book -> openBook(book) },
                                onSeriesSelected = if (seriesDetailAvailable) {
                                    { seriesKey -> openSeriesByKey(seriesKey) }
                                } else null,
                                onDownload = requestDownload,
                                onCancelDownload = onCancelDownload,
                                onClearFailedDownload = onClearFailedDownload,
                                onDeleteLocalCopy = requestLocalDelete,
                                onMarkAsRead = onMarkAsRead,
                                onMarkAsUnread = onMarkAsUnread,
                                onMarkAsStatus = onMarkAsStatus
                            )
                        } else {
                            ReadingHomeScreen(
                                state = state,
                                listState = homeListState,
                                modifier = Modifier.padding(contentPadding),
                                onRefresh = onRefresh,
                                cachedCoverLoader = cachedHomeCoverLoader,
                                artworkBooksLoader = homeArtworkBooksLoader,
                                artworkCoverLoader = homeArtworkCoverLoader,
                                bannerCache = homeBannerCache,
                                onSeeAllLibraries = { showHomeLibraryPicker = true },
                                coverLoader = coverLoader,
                                localBooksLoader = localBooksLoader,
                                usesLocalBooksAsHome = homeUsesLocalBooksAsHome,
                                canEditReadingStatus = readingStatusOptions.isNotEmpty(),
                                onOpenLibrary = openLibraries,
                                onLibraryTileSelected = openSpecificLibrary,
                                onBookSelected = { book -> openBook(book) },
                                onContinueBook = onContinueBook,
                                localOnDeckEnabled = appPreferences.showOnDeckWhenShelfSyncDisabled,
                                onHomeSectionSelected = { section -> openHomeSection(section, null) },
                                onSeriesSelected = if (seriesDetailAvailable) {
                                    { seriesKey -> openSeriesByKey(seriesKey) }
                                } else null,
                                onDownload = requestDownload,
                                onCancelDownload = onCancelDownload,
                                onClearFailedDownload = onClearFailedDownload,
                                onDeleteLocalCopy = requestLocalDelete,
                                onMarkAsRead = onMarkAsRead,
                                onMarkAsUnread = onMarkAsUnread,
                                onMarkAsStatus = onMarkAsStatus,
                                onRemoveFromCurrentlyReading = onRemoveFromCurrentlyReading
                            )
                        }
                    }

                    LibrariesDestination -> {
                        var libraryTab by rememberSaveable(entry.id.value) {
                            mutableStateOf(LibraryTab.BROWSE)
                        }
                        LibraryContentScreen(
                            state = state,
                            tab = libraryTabForAvailability(libraryTab, libraryRecommendationsAvailable),
                            onTabChange = { libraryTab = it },
                            libraryRecommendationsAvailable = libraryRecommendationsAvailable,
                            modifier = Modifier.padding(contentPadding),
                            isRefreshing = state.isRefreshing,
                            onRefresh = onRefresh,
                            onLoadMoreLibraryBooks = onLoadMoreLibraryBooks,
                            completeLibraryCatalogOnBrowseOpenAvailable = completeLibraryCatalogOnBrowseOpenAvailable,
                            onLoadCompleteLibraryOnBrowseOpen = onLoadCompleteLibraryOnBrowseOpen,
                            onNavigateCatalogFeed = onNavigateCatalogFeed,
                            onNavigateCatalogBack = ::navigateBack,
                            libraryBookCatalogAvailable = libraryBookCatalogAvailable,
                            libraryCatalogNavigationAvailable = libraryCatalogNavigationAvailable,
                            seriesCatalogLoader = seriesCatalogLoader,
                            seriesDetailLoader = seriesDetailLibraryLoader,
                            catalogImageLoader = catalogImageLoader,
                            localBooksLoader = localBooksLoader,
                            coverLoader = coverLoader,
                            bookDetailLoader = bookDetailLoader,
                            onBookSelected = { book -> openBook(book) },
                            onSeriesSelected = if (seriesDetailAvailable) {
                                { seriesKey, seriesName ->
                                    if (seriesName == null) {
                                        openSeriesByKey(seriesKey)
                                    } else {
                                        openSeries(seriesKey, seriesName)
                                    }
                                }
                            } else null,
                            onRemoveFromCurrentlyReading = onRemoveFromCurrentlyReading,
                            onDownload = requestDownload,
                            onBulkDownload = requestBulkDownload,
                            onCancelDownload = onCancelDownload,
                            onClearFailedDownload = onClearFailedDownload,
                            onDeleteLocalCopy = requestLocalDelete,
                            onDeleteLocalCopies = requestLocalDeleteCopies,
                            onMarkAsRead = onMarkAsRead,
                            onMarkAsUnread = onMarkAsUnread,
                            onMarkAsStatus = onMarkAsStatus,
                            appPreferences = appPreferences,
                            onAppPreferencesChange = onAppPreferencesChange,
                            onLocalBooksSelected = {
                                navigateTo(DownloadsDestination(state.selectedLibraryId))
                            },
                            onHomeSectionSelected = { section ->
                                openHomeSection(section, state.selectedLibraryId)
                            }
                        )
                    }

                    SearchDestination -> {
                        var query by rememberSaveable(entry.id.value) { mutableStateOf("") }
                        val persistRecentSearch: (String) -> Unit = { submittedQuery ->
                            val updatedSearches = recordRecentSearch(appPreferences.recentSearches, submittedQuery)
                            if (updatedSearches != appPreferences.recentSearches) {
                                onAppPreferencesChange(appPreferences.copy(recentSearches = updatedSearches))
                            }
                        }
                        val onSearchCompleted by rememberUpdatedState(persistRecentSearch)
                        val remoteSearchResults by produceState<List<BookSummary>?>(
                            initialValue = null,
                            query
                        ) {
                            value = null
                            if (query.isNotBlank()) {
                                delay(300)
                                val completedResults = searchBooks(query)
                                value = completedResults
                                onSearchCompleted(query)
                            }
                        }
                        SearchLayerContent(
                            query = query,
                            onQueryChange = { query = it },
                            recentSearches = appPreferences.recentSearches,
                            onRecentSearchSelected = { search ->
                                persistRecentSearch(search)
                                query = search
                            },
                            onSearchSubmitted = persistRecentSearch,
                            onRecentSearchRemoved = { search ->
                                onAppPreferencesChange(
                                    appPreferences.copy(
                                        recentSearches = removeRecentSearch(appPreferences.recentSearches, search)
                                    )
                                )
                            },
                            onClearRecentSearches = {
                                onAppPreferencesChange(appPreferences.copy(recentSearches = emptyList()))
                            },
                            books = remoteSearchResults.orEmpty(),
                            isSearching = query.isNotBlank() && remoteSearchResults == null,
                            state = state,
                            modifier = Modifier.padding(contentPadding),
                            coverLoader = coverLoader,
                            onBookSelected = { book -> openBook(book) },
                            onDownload = requestDownload,
                            onCancelDownload = onCancelDownload,
                            onDeleteLocalCopy = requestLocalDelete,
                            onMarkAsRead = onMarkAsRead,
                            onMarkAsUnread = onMarkAsUnread,
                            onMarkAsStatus = onMarkAsStatus
                        )
                    }

                    MeDestination -> MyPageScreen(
                        modifier = Modifier.padding(contentPadding),
                        downloadActivity = downloadActivity,
                        seriesAvailable = seriesCatalogAvailable,
                        authorsAvailable = authorsAvailable,
                        annotationsAvailable = annotationsAvailable,
                        statisticsAvailable = statisticsAvailable,
                        achievementsAvailable = achievementsAvailable,
                        sessionActionLabel = sessionActionLabel,
                        onCollections = openCollections,
                        onSeries = openSeriesCatalog,
                        onAuthors = openAuthorsCatalog,
                        onAnnotations = openAnnotations,
                        onLocalBooks = openLocalBooks,
                        onStatistics = openStatistics,
                        onAchievements = openAchievements,
                        onOptions = openOptions,
                        onFaq = openFaq,
                        onAbout = openAbout,
                        onChangeServer = openChangeServerEditor,
                        onForgetSavedLoginCredentials = onForgetSavedLoginCredentials,
                        onSessionAction = performSessionAction,
                        onOfflineSignOut = offlineSignOut
                    )

                    is DownloadsDestination -> LocalBooksScreen(
                        state = state,
                        modifier = Modifier.padding(contentPadding),
                        loader = localBooksLoader,
                        onBrowse = openLibraries,
                        libraryId = destination.libraryId.takeUnless { homeUsesLocalBooksAsHome },
                        coverLoader = coverLoader,
                        onBookSelected = { book -> openBook(book) },
                        onDeleteLocalCopy = requestLocalDelete,
                        onDownload = requestDownload,
                        onCancelDownload = onCancelDownload,
                        onClearFailedDownload = onClearFailedDownload,
                        onClearAllFailedDownloads = onClearAllFailedDownloads,
                        confirmDeleteLocalCopy = appPreferences.confirmDeleteLocalCopy,
                        onDeleteLocalCopies = requestLocalDeleteCopies,
                        onMarkAsRead = onMarkAsRead,
                        onMarkAsUnread = onMarkAsUnread,
                        onMarkAsStatus = onMarkAsStatus,
                        appPreferences = appPreferences,
                        onAppPreferencesChange = onAppPreferencesChange
                    )

                    CollectionsDestination -> CollectionsCatalogScreen(
                        serverUrl = state.serverUrl,
                        profileId = state.profileId,
                        collectionsLoader = collectionsLoader,
                        collectionsAvailable = collectionsAvailable,
                        smartScopesLoader = smartScopesLoader,
                        smartScopesAvailable = smartScopesAvailable,
                        collectionBooksPageLoader = collectionBooksPageLoader,
                        smartScopeBooksPageLoader = smartScopeBooksPageLoader,
                        cachedCollections = collectionEntries,
                        cachedAtMillis = collectionEntriesFetchedAtMillis,
                        cacheKey = cacheWarmupScope,
                        cacheRevision = state.catalogRefreshedAtMillis ?: 0L,
                        onCollectionsLoaded = { entries, fetchedAtMillis ->
                            collectionEntries = entries
                            if (fetchedAtMillis != null) {
                                collectionEntriesFetchedAtMillis = fetchedAtMillis
                            }
                        },
                        onCollectionSelected = ::openCollection,
                        modifier = Modifier.padding(contentPadding)
                    )

                    is CollectionDetailDestination -> {
                        val collectionSeed = (seed as? BrowserEntrySeed.Collection)?.collection
                        var savedCollection by rememberSaveable(
                            entry.id.value,
                            stateSaver = BookCollectionSaver
                        ) {
                            mutableStateOf(collectionSeed)
                        }
                        val resolvedCollection = savedCollection ?: collectionEntries.firstOrNull {
                            it.kind == destination.collectionKind && it.id == destination.collectionId
                        }
                        LaunchedEffect(resolvedCollection) {
                            if (resolvedCollection != null) {
                                if (savedCollection == null) savedCollection = resolvedCollection
                                setEntryContentLabel(entry.id, resolvedCollection.name)
                            }
                        }
                        val collection = resolvedCollection ?: BookCollection(
                            id = destination.collectionId,
                            name = stringResource(R.string.browse_collections),
                            kind = destination.collectionKind
                        )
                        CollectionBooksScreen(
                            collection = collection,
                            state = state,
                            collectionBooksPageLoader = collectionBooksPageLoader,
                            smartScopeBooksPageLoader = smartScopeBooksPageLoader,
                            coverLoader = coverLoader,
                            onBookSelected = { book -> openBook(book) },
                            onSeriesSelected = if (seriesDetailAvailable) {
                                { seriesKey, seriesName -> openSeries(seriesKey, seriesName) }
                            } else null,
                            onDownload = requestDownload,
                            onCancelDownload = onCancelDownload,
                            onClearFailedDownload = onClearFailedDownload,
                            onDeleteLocalCopy = requestLocalDelete,
                            onMarkAsRead = onMarkAsRead,
                            onMarkAsUnread = onMarkAsUnread,
                            onMarkAsStatus = onMarkAsStatus,
                            refreshToken = state.catalogRefreshedAtMillis,
                            modifier = Modifier.padding(contentPadding)
                        )
                    }

                    is BookDetailDestination -> {
                        val bookSeed = seed as? BrowserEntrySeed.Book
                        var bookSnapshot by rememberSaveable(
                            entry.id.value,
                            stateSaver = BookSelectionSaver
                        ) {
                            mutableStateOf(bookSeed?.snapshot)
                        }
                        var openSessionHistory by rememberSaveable(entry.id.value) {
                            mutableStateOf(bookSeed?.openSessionHistory == true)
                        }
                        val resolvedBook = resolveSelectedBook(
                            listOf(state.books, state.homeBooks),
                            bookSnapshot
                        ) ?: (state.books + state.homeBooks).firstOrNull { book ->
                            book.libraryId == destination.libraryId &&
                                book.id == destination.bookId &&
                                (destination.fileId == null || book.fileId == destination.fileId)
                        }
                        LaunchedEffect(entry.id.value, resolvedBook?.title) {
                            if (resolvedBook != null) {
                                if (bookSnapshot == null) {
                                    bookSnapshot = bookSelectionSnapshot(resolvedBook)
                                }
                                setEntryContentLabel(entry.id, resolvedBook.title)
                            }
                        }
                        if (resolvedBook == null) {
                            Box(
                                modifier = Modifier.fillMaxSize().padding(contentPadding),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                CatalogLoadingPlaceholder()
                            }
                        } else {
                            BookDetails(
                                book = resolvedBook,
                                openSessionHistory = openSessionHistory,
                                state = state,
                                modifier = Modifier.padding(contentPadding),
                                coverLoader = coverLoader,
                                detailLoader = bookDetailLoader,
                                cachedDetailLoader = cachedBookDetailLoader,
                                epubImageLibrarySourceLoader = epubImageLibrarySourceLoader,
                                onDownloadForEpubImageLibrary = onDownloadForEpubImageLibrary,
                                appPreferences = appPreferences,
                                sessionHistoryLoader = sessionHistoryLoader,
                                localReadingSessionHistoryLoader = localReadingSessionHistoryLoader,
                                onSessionHistoryEntryClick = onSessionHistoryEntryClick,
                                onClearSessionHistory = onClearSessionHistory,
                                serverReadingSessionsLoader = serverReadingSessionsLoader,
                                serverReadingAttemptsLoader = serverReadingAttemptsLoader,
                                onBookUserRatingChange = onBookUserRatingChange,
                                onBookCawpileChange = onBookCawpileChange,
                                onClearBookCawpile = onClearBookCawpile,
                                userRatingAvailable = userRatingAvailable,
                                seriesDetailLoader = { seriesId ->
                                    seriesDetailLibraryLoader(seriesId, resolvedBook.libraryId)
                                },
                                seriesDetailAvailable = seriesDetailAvailable,
                                onRead = { selectedBook ->
                                    routeBookDetailReadAction(
                                        book = selectedBook,
                                        onBookOpen = onBookOpen
                                    )
                                },
                                onPreview = onPreview,
                                onDownload = requestDownload,
                                onDownloadSingleFile = requestSingleFileDownload,
                                onCancelDownload = onCancelDownload,
                                onDeleteLocalCopy = requestLocalDelete,
                                onDeleteSingleLocalCopy = requestSingleLocalDelete,
                                onMarkAsStatus = onMarkAsStatus ?: { detailBook, status ->
                                    when (status) {
                                        BookReadStatus.READ -> onMarkAsRead(detailBook)
                                        BookReadStatus.UNREAD -> onMarkAsUnread(detailBook)
                                        else -> Unit
                                    }
                                },
                                readingStatusOptions = readingStatusOptions,
                                onSeriesSelected = { seriesKey ->
                                    openSeries(seriesKey, resolvedBook.seriesName, resolvedBook.libraryId)
                                },
                                onAuthorSelected = { authorName ->
                                    val sourceEntryId = entry.id
                                    browserScope.launch {
                                        authorsCatalogLoader(authorName, 0).items
                                            .firstOrNull {
                                                it.name.trim().equals(authorName.trim(), ignoreCase = true)
                                            }
                                            ?.takeIf { navigation.currentEntry.id == sourceEntryId }
                                            ?.let(::openAuthor)
                                    }
                                },
                                onBookSelected = { book ->
                                    openBook(book, replaceCurrent = true)
                                },
                                onSeriesNeighborSelected = { book, isPrevious ->
                                    openBook(
                                        book = book,
                                        replaceCurrent = true,
                                        direction = seriesBookTransitionDirection(isPrevious)
                                    )
                                },
                                onGenreSelected = { genre ->
                                    navigateTo(GenreBooksDestination(genre))
                                }
                            )
                        }
                    }

                    is SeriesDetailDestination -> {
                        val nameSeed = (seed as? BrowserEntrySeed.Series)?.name
                        var seriesName by rememberSaveable(entry.id.value) {
                            mutableStateOf(nameSeed)
                        }
                        val resolvedName = seriesName ?: (state.books + state.homeBooks)
                            .firstOrNull {
                                it.seriesId == destination.seriesKey ||
                                    it.seriesName == destination.seriesKey
                            }
                            ?.seriesName
                        LaunchedEffect(entry.id.value, resolvedName) {
                            if (resolvedName != null) {
                                if (seriesName == null) seriesName = resolvedName
                                setEntryContentLabel(entry.id, resolvedName)
                            }
                        }
                        SeriesDetails(
                            seriesKey = destination.seriesKey,
                            seriesNameHint = resolvedName,
                            onSeriesNameResolved = { name ->
                                seriesName = name
                                setEntryContentLabel(entry.id, name)
                            },
                            books = (state.books + state.homeBooks).distinctBy { it.id to it.fileId },
                            libraries = state.libraries,
                            groupingMode = appPreferences.seriesGroupingMode,
                            onGroupingModeChange = { mode ->
                                onAppPreferencesChange(
                                    appPreferences.copy(seriesGroupingMode = mode)
                                )
                            },
                            modifier = Modifier.padding(contentPadding),
                            coverLoader = coverLoader,
                            detailLoader = { seriesId ->
                                seriesDetailLibraryLoader(seriesId, destination.libraryId)
                            },
                            bookDetailLoader = bookDetailLoader,
                            onBookSelected = { book -> openBook(book) },
                            onDeleteLocalCopy = requestLocalDelete,
                            onDeleteLocalCopies = requestLocalDeleteCopies,
                            downloadState = state,
                            onDownload = requestDownload,
                            onBulkDownload = requestBulkDownload,
                            onCancelDownload = onCancelDownload,
                            onClearFailedDownload = onClearFailedDownload,
                            onMarkAsRead = onMarkAsRead,
                            onMarkAsUnread = onMarkAsUnread,
                            onMarkAsStatus = onMarkAsStatus,
                            onGenreSelected = { genre ->
                                navigateTo(SeriesGenreListDestination(genre))
                            }
                        )
                    }

                    is AuthorDetailDestination -> {
                        val authorSeed = (seed as? BrowserEntrySeed.Author)?.author
                        var savedAuthor by rememberSaveable(
                            entry.id.value,
                            stateSaver = AuthorSelectionSaver
                        ) {
                            mutableStateOf(authorSeed)
                        }
                        val author = savedAuthor ?: AuthorSummary(
                            id = destination.authorId,
                            name = destination.authorId
                        )
                        LaunchedEffect(entry.id.value, savedAuthor?.name) {
                            savedAuthor?.name?.let { name ->
                                setEntryContentLabel(entry.id, name)
                            }
                        }
                        AuthorDetails(
                            author = author,
                            modifier = Modifier.padding(contentPadding),
                            booksLoader = authorBooksLoader,
                            coverLoader = coverLoader,
                            onAuthorResolved = { resolved ->
                                val resolvedName = resolved.name.trim().takeIf { name ->
                                    name.isNotEmpty() && name != destination.authorId
                                }
                                if (resolvedName != null) {
                                    val resolvedAuthor = if (resolved.name == resolvedName) {
                                        resolved
                                    } else {
                                        resolved.copy(name = resolvedName)
                                    }
                                    if (savedAuthor != resolvedAuthor) savedAuthor = resolvedAuthor
                                    setEntryContentLabel(entry.id, resolvedName)
                                }
                            },
                            onBookSelected = { book -> openBook(book) },
                            downloadState = state,
                            onDownload = requestDownload,
                            onCancelDownload = onCancelDownload,
                            onClearFailedDownload = onClearFailedDownload,
                            onDeleteLocalCopy = requestLocalDelete,
                            onMarkAsRead = onMarkAsRead,
                            onMarkAsUnread = onMarkAsUnread,
                            onMarkAsStatus = onMarkAsStatus
                        )
                    }

                    is SeriesCatalogDestination -> SeriesCatalogScreen(
                        catalogScope = state.serverUrl to state.profileId,
                        sessionGeneration = state.sessionGeneration,
                        query = "",
                        initialFilter = SeriesCatalogFilter(libraryId = destination.libraryId),
                        persistenceKey = destination.persistenceKey,
                        appPreferences = appPreferences,
                        onAppPreferencesChange = onAppPreferencesChange,
                        libraryOptions = state.libraries,
                        books = state.homeBooks,
                        loadAllPages = true,
                        cacheRevision = state.catalogRefreshedAtMillis ?: 0L,
                        modifier = Modifier.padding(contentPadding),
                        loader = seriesCatalogLoader,
                        imageLoader = catalogImageLoader,
                        bookDetailLoader = bookDetailLoader,
                        seriesDetailLoader = seriesDetailLibraryLoader,
                        onBulkDownload = requestBulkDownload,
                        onDeleteLocalCopies = requestLocalDeleteCopies,
                        onMarkAsStatus = onMarkAsStatus,
                        onSeriesSelected = if (seriesDetailAvailable) {
                            { series -> openSeries(series.id, series.name, series.libraryId) }
                        } else null
                    )

                    is SeriesGenreListDestination -> SeriesCatalogScreen(
                        catalogScope = state.serverUrl to state.profileId,
                        sessionGeneration = state.sessionGeneration,
                        query = "",
                        initialFilter = SeriesCatalogFilter(genre = destination.genre),
                        persistenceKey = "series-genre:all:${destination.genre}",
                        appPreferences = appPreferences,
                        onAppPreferencesChange = onAppPreferencesChange,
                        libraryOptions = state.libraries,
                        books = state.homeBooks,
                        cacheRevision = state.catalogRefreshedAtMillis ?: 0L,
                        modifier = Modifier.padding(contentPadding),
                        loader = seriesCatalogLoader,
                        imageLoader = catalogImageLoader,
                        bookDetailLoader = bookDetailLoader,
                        seriesDetailLoader = seriesDetailLibraryLoader,
                        onBulkDownload = requestBulkDownload,
                        onDeleteLocalCopies = requestLocalDeleteCopies,
                        onMarkAsStatus = onMarkAsStatus,
                        onSeriesSelected = if (seriesDetailAvailable) {
                            { series -> openSeries(series.id, series.name, series.libraryId) }
                        } else null
                    )

                    AuthorsCatalogDestination -> AuthorsCatalogScreen(
                        query = "",
                        modifier = Modifier.padding(contentPadding),
                        loader = authorsCatalogLoader,
                        imageLoader = catalogImageLoader,
                        onAuthorSelected = ::openAuthor,
                        cacheKey = cacheWarmupScope,
                        cacheRevision = state.catalogRefreshedAtMillis ?: 0L
                    )

                    AnnotationsDestination -> AnnotationsScreen(
                        loader = annotationsLoader,
                        onAnnotationSelected = onAnnotationSelected,
                        onBookDetails = ::openBook,
                        onUpdateAnnotation = onUpdateAnnotation,
                        onTrashAnnotation = onTrashAnnotation,
                        onRestoreAnnotation = onRestoreAnnotation,
                        onPurgeAnnotation = onPurgeAnnotation,
                        modifier = Modifier.padding(contentPadding),
                        cacheKey = cacheWarmupScope,
                        cacheRevision = state.catalogRefreshedAtMillis ?: 0L
                    )

                    StatisticsDestination -> StatisticsScreen(
                        loader = statisticsLoader,
                        dayDetailLoader = readingDayDetailLoader,
                        modifier = Modifier.padding(contentPadding),
                        cacheKey = cacheWarmupScope,
                        cacheRevision = state.catalogRefreshedAtMillis ?: 0L,
                        contentAvailableHint = statisticsAvailable
                    )

                    AchievementsDestination -> AchievementsScreen(
                        loader = achievementsLoader,
                        modifier = Modifier.padding(contentPadding),
                        cacheKey = cacheWarmupScope,
                        cacheRevision = state.catalogRefreshedAtMillis ?: 0L,
                        contentAvailableHint = achievementsAvailable
                    )

                    is OptionsDestination,
                    is SettingsCategoryDestination,
                    is SettingsSubpageDestination -> {
                        val category = when (destination) {
                            is SettingsCategoryDestination -> destination.category
                            is SettingsSubpageDestination -> destination.category
                            else -> null
                        }
                        val subDestination =
                            (destination as? SettingsSubpageDestination)?.subDestination
                        OptionsScreen(
                            preferences = appPreferences,
                            libraries = state.libraries,
                            serverUrl = state.serverUrl,
                            profileId = state.profileId,
                            homeShelfPreferences = state.homeShelfPreferences,
                            onPreferencesChange = onAppPreferencesChange,
                            storageUsageLoader = storageUsageLoader,
                            onClearCache = onClearCache,
                            offlineCacheAvailable = offlineCacheAvailable,
                            offlineCacheStatusLoader = offlineCacheStatusLoader,
                            onStartOfflineCacheUpdate = onStartOfflineCacheUpdate,
                            onCancelOfflineCacheUpdate = onCancelOfflineCacheUpdate,
                            onClearOfflineCache = onClearOfflineCache,
                            controlledSelectedCategory = category,
                            controlledSubDestination = subDestination,
                            onSelectedCategoryChange = { next ->
                                if (navigation.currentEntry.id == entry.id) {
                                    if (next == null) {
                                        navigateBack()
                                    } else {
                                        navigateTo(SettingsCategoryDestination(next))
                                    }
                                }
                            },
                            onSubDestinationChange = { next ->
                                if (navigation.currentEntry.id == entry.id) {
                                    if (next == null) {
                                        if (navigation.currentEntry.destination is SettingsSubpageDestination) {
                                            navigateBack()
                                        }
                                    } else {
                                        category?.let {
                                            navigateTo(SettingsSubpageDestination(it, next))
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.padding(contentPadding)
                        )
                    }

                    AboutDestination -> AboutScreen(
                        state = state,
                        modifier = Modifier.padding(contentPadding),
                        releaseCheckStatus = releaseCheckStatus,
                        onCheckForUpdates = onCheckForUpdates
                    )

                    is HomeSectionDestination -> {
                        val section = destination.section
                        val serverWide = destination.libraryId == null
                        val downloadedLocalBooks = if (
                            homeUsesLocalBooksAsHome && section == HomeSection.CURRENTLY_READING
                        ) {
                            rememberLocalBooksShelf(state, localBooksLoader).books.orEmpty()
                        } else {
                            emptyList()
                        }
                        if (section in setOf(
                                HomeSection.RECENTLY_ADDED_SERIES,
                                HomeSection.RECENTLY_UPDATED_SERIES
                            )
                        ) {
                            if (state.homeShelves.isServerProvided) {
                                SeriesCatalogScreen(
                                    catalogScope = state.serverUrl to state.profileId,
                                    sessionGeneration = state.sessionGeneration,
                                    query = "",
                                    initialFilter = SeriesCatalogFilter(
                                        libraryId = state.selectedLibraryId.takeUnless { serverWide },
                                        sort = SeriesSortOption.LAST_ADDED,
                                        direction = SortDirection.DESCENDING,
                                        homeSection = section
                                    ),
                                    persistenceKey = "home-series:$section:${
                                        destination.libraryId ?: state.selectedLibraryId
                                    }",
                                    appPreferences = appPreferences,
                                    onAppPreferencesChange = onAppPreferencesChange,
                                    libraryOptions = state.libraries,
                                    books = emptyList(),
                                    loadAllPages = false,
                                    showJumpRail = false,
                                    enablePagination = false,
                                    cacheRevision = state.catalogRefreshedAtMillis ?: 0L,
                                    modifier = Modifier.padding(contentPadding),
                                    loader = seriesCatalogLoader,
                                    imageLoader = catalogImageLoader,
                                    bookDetailLoader = bookDetailLoader,
                                    seriesDetailLoader = seriesDetailLibraryLoader,
                                    onBulkDownload = requestBulkDownload,
                                    onDeleteLocalCopies = requestLocalDeleteCopies,
                                    onMarkAsStatus = onMarkAsStatus,
                                    onSeriesSelected = if (seriesDetailAvailable) {
                                        { series -> openSeries(series.id, series.name, series.libraryId) }
                                    } else null
                                )
                            } else {
                                HomeSeriesSectionScreen(
                                    section = section,
                                    books = homeSectionSourceBooks(
                                        state = state,
                                        section = section,
                                        serverWide = serverWide
                                    ),
                                    state = state,
                                    serverWide = serverWide && !state.homeShelves.isServerProvided,
                                    recentBooksPageLoader = recentBooksPageLoader,
                                    seriesCatalogLoader = seriesCatalogLoader,
                                    modifier = Modifier.padding(contentPadding),
                                    imageLoader = catalogImageLoader,
                                    onSeriesSelected = if (seriesDetailAvailable) {
                                        { series -> openSeries(series.id, series.name, series.libraryId) }
                                    } else null
                                )
                            }
                        } else {
                            val aggregatedOnDeck = if (
                                section == HomeSection.ON_DECK && serverWide
                            ) {
                                aggregateHomeReadingShelf(
                                    state,
                                    HomeSection.ON_DECK,
                                    appPreferences.showOnDeckWhenShelfSyncDisabled,
                                    series = true
                                )
                            } else {
                                emptyList()
                            }
                            if (aggregatedOnDeck.isNotEmpty()) {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(LocalLibraryCardSize.current.gridMinSize),
                                    modifier = Modifier.padding(contentPadding).fillMaxSize(),
                                    contentPadding = PaddingValues(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    gridItems(
                                        aggregatedOnDeck,
                                        key = { "${it.libraryId}:${it.seriesId ?: it.id}" }
                                    ) { item ->
                                        val name = item.seriesName ?: item.title
                                        BookPosterCard(
                                            item,
                                            coverLoader,
                                            displayTitle = name,
                                            enabled = seriesDetailAvailable,
                                            useBookAspectRatioForSlot = true,
                                            onClick = { openSeries(item.seriesId ?: name, name) }
                                        )
                                    }
                                }
                            } else {
                                HomeSectionScreen(
                                    section = section,
                                    books = homeSectionSourceBooks(
                                        state = state,
                                        section = section,
                                        serverWide = serverWide,
                                        downloadedLocalBooks = downloadedLocalBooks,
                                        usesLocalBooksAsHome = homeUsesLocalBooksAsHome
                                    ),
                                    state = state,
                                    localOnDeckEnabled = appPreferences.showOnDeckWhenShelfSyncDisabled,
                                    serverWide = serverWide,
                                    canEditReadingStatus = readingStatusOptions.isNotEmpty(),
                                    recentBooksPageLoader = recentBooksPageLoader,
                                    modifier = Modifier.padding(contentPadding),
                                    coverLoader = coverLoader,
                                    onBookSelected = { book -> openBook(book) },
                                    onDownload = requestDownload,
                                    onCancelDownload = onCancelDownload,
                                    onClearFailedDownload = onClearFailedDownload,
                                    onDeleteLocalCopy = requestLocalDelete,
                                    onMarkAsRead = onMarkAsRead,
                                    onMarkAsUnread = onMarkAsUnread,
                                    onMarkAsStatus = onMarkAsStatus
                                )
                            }
                        }
                    }

                    is GenreBooksDestination -> GenreBooksScreen(
                        genre = destination.genre,
                        state = state,
                        modifier = Modifier.padding(contentPadding),
                        loader = libraryBooksPageLoader,
                        coverLoader = coverLoader,
                        onBookSelected = { book -> openBook(book) },
                        onDownload = requestDownload,
                        onCancelDownload = onCancelDownload,
                        onClearFailedDownload = onClearFailedDownload,
                        onDeleteLocalCopy = requestLocalDelete,
                        onMarkAsRead = onMarkAsRead,
                        onMarkAsUnread = onMarkAsUnread,
                        onMarkAsStatus = onMarkAsStatus
                    )

                    else -> Box(
                        modifier = Modifier.fillMaxSize().padding(contentPadding),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        CatalogLoadingPlaceholder()
                    }
                }
            }
        }
    }

    Row(modifier = Modifier.fillMaxSize()) {
        if (tabletLayoutEnabled) {
            Surface(
                modifier = Modifier
                    .requiredWidth(104.dp)
                    .fillMaxHeight(),
                color = MaterialTheme.colorScheme.surface
            ) {
                TabletBrowserNavigationRail(
                    selected = navigation.activePrimary,
                    downloadActivity = downloadActivity,
                    onHome = openHome,
                    onLibraries = openLibraries,
                    onSearch = openSearch,
                    onMy = openMy
                )
            }
        }
        Scaffold(
            modifier = Modifier.weight(1f),
            topBar = {
            Column {
            BrowserTopBar(
                title = currentPageTitle,
                titleContent = if (
                    libraryTitlePickerVisible(currentDestination, state)
                ) {
                    {
                        LibraryTitlePicker(
                            expanded = showLibraryPicker,
                            libraries = state.libraries,
                            selectedLibraryName = selectedLibraryName,
                            selectedLibraryId = state.selectedLibraryId,
                            loading = state.isLoadingLibraries,
                            onExpandedChange = { showLibraryPicker = it },
                            onLibrarySelected = openSpecificLibrary,
                            canRemoveLibrary = canRemoveLibraryDefinition(activeServerProfile),
                            onRemoveLibrary = { libraryId ->
                                showLibraryPicker = false
                                pendingLibraryRemovalId = libraryId
                            }
                        )
                    }
                } else {
                    null
                },
                onSearch = openSearch,
                showSearchAction = !showBrowserBottomNavigation &&
                    currentDestination !is SearchDestination &&
                    currentDestination !is MeDestination,
                backAction = fileLibraryTopBarBackAction(
                    destination = currentDestination,
                    state = state,
                    backAction = browserBackAction
                ),
                breadcrumbParent = fileLibraryTopBarBreadcrumb(
                    destination = currentDestination,
                    state = state,
                    breadcrumb = browserBreadcrumbParent
                ),
                onCreateLibrary = if (
                    currentDestination is LibrariesDestination &&
                    state.catalogRootTargetId == LIBRARY_SOURCES_ROOT_TARGET
                ) {
                    { showLibraryDefinitionAdd = true }
                } else {
                    null
                }
            )
            state.offlineSessionNotice?.takeIf { state.isOfflineSnapshot }?.let { notice ->
                // The top bar slot spans the whole window since edge-to-edge, so keep the banner
                // clear of a side navigation bar the way the top app bar above it is.
                OfflineSessionBanner(
                    notice = notice,
                    onSignIn = onSignIn,
                    onRetry = onRefresh,
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
                    )
                )
            }
            }
        },
        bottomBar = {
            Column(
                modifier = if (showBrowserBottomNavigation) {
                    Modifier
                } else {
                    Modifier.navigationBarsPadding()
                }
            ) {
                bottomOverlay?.invoke()
                if (!tabletLayoutEnabled && showBrowserBottomNavigation) {
                    BrowserBottomNavigation(
                        selected = navigation.activePrimary,
                        downloadActivity = downloadActivity,
                        onHome = openHome,
                        onLibraries = openLibraries,
                        onSearch = openSearch,
                        onMy = openMy
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize()) {
            BrowserTransitionHost(
                target = presentedTransitionTarget,
                outgoing = outgoingTransitionTarget,
                navigationMotionDisabled = navigationMotionDisabled,
                subpageSlideDurationMillis = subpageSlideDurationMillis,
                tabletLayoutEnabled = tabletLayoutEnabled,
                onFinished = { finishedSequence ->
                    if (presentedTransitionTarget.sequence == finishedSequence) {
                        outgoingTransitionTarget = null
                    }
                }
            ) { entry ->
                RenderBrowserEntry(entry, padding)
            }
            state.message?.let { message ->
                OrbitMessage(
                    text = message,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(padding)
                        .padding(16.dp),
                    tone = if (state.isOfflineSnapshot) OrbitMessageTone.OFFLINE else OrbitMessageTone.ERROR,
                    onDismiss = onDismissMessage
                )
            }
        }
    }
    }
}

internal fun serverUrlsMatch(current: String, candidate: String): Boolean {
    val currentNormalized = normalizeServerUrl(current)?.toHttpUrlOrNull() ?: return false
    val candidateNormalized = normalizeServerUrl(candidate)?.toHttpUrlOrNull() ?: return false
    return currentNormalized == candidateNormalized
}

@Composable
private fun navigationText(
    key: String,
    destination: AppDestination? = null
): String = when (key) {
    "home" -> stringResource(R.string.browse_home)
    "library" -> stringResource(R.string.browse_library)
    "search" -> stringResource(R.string.browse_search)
    "me" -> stringResource(R.string.browse_my)
    "downloads" -> stringResource(R.string.browse_downloads)
    "collections", "collection" -> stringResource(R.string.browse_collections)
    "collection_detail" -> stringResource(R.string.browse_collections)
    "series" -> stringResource(R.string.browse_series)
    "series_genre" -> {
        val genre = (destination as? SeriesGenreListDestination)?.genre
        if (genre != null) {
            stringResource(R.string.browse_series_genre_title, genre)
        } else {
            stringResource(R.string.browse_series)
        }
    }
    "authors" -> stringResource(R.string.browse_authors)
    "author" -> stringResource(R.string.browse_author)
    "annotations" -> stringResource(R.string.browse_annotations)
    "statistics" -> stringResource(R.string.browse_statistics)
    "achievements" -> stringResource(R.string.browse_achievements)
    "options" -> stringResource(R.string.browse_options)
    "settings_category" -> (destination as? SettingsCategoryDestination)
        ?.let { stringResource(it.category.titleRes) }
        ?: stringResource(R.string.browse_options)
    "settings_subpage" -> when (
        (destination as? SettingsSubpageDestination)?.subDestination
    ) {
        "android_auto" -> "Android Auto" // i18n-ignore: product name
        else -> stringResource(R.string.browse_options)
    }
    "about" -> stringResource(R.string.browse_about)
    "home_section" -> (destination as? HomeSectionDestination)
        ?.let { stringResource(it.section.titleRes) }
        ?: stringResource(R.string.browse_home)
    "genre_books" -> (destination as? GenreBooksDestination)
        ?.let { stringResource(R.string.browse_books_genre_title, it.genre) }
        ?: stringResource(R.string.browse_home)
    "book_details" -> stringResource(R.string.browse_book_details)
    else -> stringResource(R.string.browse_home)
}

private fun browserDestinationTestId(destination: AppDestination): String = when (destination) {
    HomeDestination -> "home"
    LibrariesDestination -> "library"
    SearchDestination -> "search"
    MeDestination -> "my"
    is DownloadsDestination -> "local_books"
    CollectionsDestination -> "collections"
    is CollectionDetailDestination -> "collection_detail"
    is SeriesCatalogDestination -> "series"
    is SeriesGenreListDestination -> "series_genre"
    is SeriesDetailDestination -> "series_details"
    AuthorsCatalogDestination -> "authors"
    is AuthorDetailDestination -> "author_details"
    AnnotationsDestination -> "annotations"
    StatisticsDestination -> "statistics"
    AchievementsDestination -> "achievements"
    OptionsDestination, is SettingsCategoryDestination, is SettingsSubpageDestination -> "options"
    AboutDestination -> "about"
    is HomeSectionDestination -> "home_section"
    is GenreBooksDestination -> "genre_books"
    is BookDetailDestination -> "book_details"
    else -> "unknown"
}

@Composable
private fun BrowserTopBar(
    title: String,
    backAction: (() -> Unit)? = null,
    breadcrumbParent: String? = null,
    titleContent: (@Composable () -> Unit)? = null,
    onSearch: () -> Unit,
    showSearchAction: Boolean = true,
    onCreateLibrary: (() -> Unit)? = null
) {
    BookOrbitTopBar(
        title = title,
        backAction = backAction,
        breadcrumb = breadcrumbParent?.let { parent -> "$parent › $title" },
        titleContent = titleContent,
        modifier = if (TabletLayout.state.enabled) {
            Modifier.padding(top = 12.dp)
        } else {
            Modifier
        },
        actions = {
            onCreateLibrary?.let { createLibrary ->
                TextButton(
                    onClick = createLibrary,
                    modifier = Modifier.testTag("create-library-top-bar-action")
                ) {
                    Text(stringResource(R.string.library_source_create_library))
                }
            }
            if (shouldShowBrowserSearchAction(showSearchAction, LocalLibrarySearchAvailable.current)) {
                IconButton(onClick = onSearch) {
                    Icon(Icons.Default.Search, contentDescription = stringResource(R.string.browse_search))
                }
            }
        }
    )
}

@Composable
private fun LibraryTitlePicker(
    expanded: Boolean,
    libraries: List<LibrarySummary>,
    selectedLibraryName: String,
    selectedLibraryId: String?,
    loading: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onLibrarySelected: (String) -> Unit,
    canRemoveLibrary: Boolean,
    onRemoveLibrary: (String) -> Unit
) {
    val openLibrarySelectorDescription = stringResource(R.string.cd_open_library_selector)
    Box {
        Row(
            modifier = Modifier
                .testTag("library-title-picker")
                .clip(MaterialTheme.shapes.small)
                .clickable { onExpandedChange(true) }
                .semantics {
                    contentDescription = openLibrarySelectorDescription
                    role = Role.Button
                }
                .padding(end = 4.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                stringResource(R.string.browse_library),
                modifier = Modifier.testTag("book_orbit_top_bar_title"),
                style = bookOrbitPageTitleTextStyle(),
                maxLines = 1
            )
            Text(
                selectedLibraryName,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 15.sp,
                    lineHeight = 18.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(start = 6.dp, bottom = 1.dp)
                    .testTag("library-title-selected-name")
            )
            Icon(
                Icons.Default.ArrowDropDown,
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .testTag("library-title-chevron"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) }
        ) {
            when {
                loading -> DropdownMenuItem(
                    text = { Text(stringResource(R.string.browse_loading_libraries)) },
                    onClick = {},
                    enabled = false
                )
                libraries.isEmpty() -> DropdownMenuItem(
                    text = { Text(stringResource(R.string.browse_no_libraries_found)) },
                    onClick = {},
                    enabled = false
                )
                else -> {
                    libraries.forEach { library ->
                        DropdownMenuItem(
                            text = { Text(library.name) },
                            onClick = { onLibrarySelected(library.id) },
                            leadingIcon = {
                                RadioButton(
                                    selected = library.id == selectedLibraryId,
                                    onClick = null
                                )
                            },
                            modifier = Modifier.testTag("library-picker-item-${library.id}")
                        )
                    }
                    if (canRemoveLibrary && selectedLibraryId != null && libraries.any { it.id == selectedLibraryId }) {
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.library_source_remove_library)) },
                            onClick = { onRemoveLibrary(selectedLibraryId) },
                            modifier = Modifier.testTag("library-picker-remove-library")
                        )
                    }
                }
            }
        }
    }
}

private val MainNavigationSelectedColor = Color(0xFF3B4954)

@Composable
private fun TabletBrowserNavigationRail(
    selected: PrimaryRoot,
    downloadActivity: DownloadActivitySummary,
    onHome: () -> Unit,
    onLibraries: () -> Unit,
    onSearch: () -> Unit,
    onMy: () -> Unit
) {
    val colorEink = LocalColorEinkTheme.current
    val downloadStatus = downloadActivityStatusText(downloadActivity)
    val itemColors = if (colorEink) {
        NavigationRailItemDefaults.colors(
            selectedIconColor = Color.White,
            selectedTextColor = MaterialTheme.colorScheme.onSurface,
            indicatorColor = MainNavigationSelectedColor,
            unselectedIconColor = MaterialTheme.colorScheme.onSurface,
            unselectedTextColor = MaterialTheme.colorScheme.onSurface,
            disabledIconColor = MaterialTheme.colorScheme.outline,
            disabledTextColor = MaterialTheme.colorScheme.outline
        )
    } else {
        NavigationRailItemDefaults.colors(
            selectedIconColor = Color.White,
            selectedTextColor = MaterialTheme.colorScheme.onSurface,
            indicatorColor = MainNavigationSelectedColor
        )
    }

    NavigationRail(
        modifier = Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .fillMaxHeight()
            .testTag("browser_tablet_navigation"),
        containerColor = Color.Transparent
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            NavigationRailItem(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .testTag("tablet_navigation_search"),
                selected = selected == PrimaryRoot.SEARCH,
                onClick = onSearch,
                icon = { Icon(Icons.Default.Search, contentDescription = null) },
                label = { Text(stringResource(R.string.browse_search)) },
                colors = itemColors
            )
            Column(
                modifier = Modifier.align(Alignment.Center),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NavigationRailItem(
                    modifier = Modifier.testTag("tablet_navigation_home"),
                    selected = selected == PrimaryRoot.HOME,
                    onClick = onHome,
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text(stringResource(R.string.browse_home)) },
                    colors = itemColors
                )
                NavigationRailItem(
                    modifier = Modifier.testTag("tablet_navigation_libraries"),
                    selected = selected == PrimaryRoot.LIBRARIES,
                    onClick = onLibraries,
                    icon = {
                        Icon(
                            Icons.Default.LocalLibrary,
                            contentDescription = stringResource(R.string.browse_cd_libraries)
                        )
                    },
                    label = { Text(stringResource(R.string.browse_libraries)) },
                    colors = itemColors
                )
                NavigationRailItem(
                    modifier = Modifier
                        .testTag("tablet_navigation_my")
                        .semantics {
                            downloadStatus?.let { stateDescription = it }
                        },
                    selected = selected == PrimaryRoot.ME,
                    onClick = onMy,
                    icon = {
                        DownloadActivityBadgeIcon(
                            icon = Icons.Default.Person,
                            contentDescription = stringResource(R.string.browse_my),
                            summary = downloadActivity,
                            colorEink = colorEink
                        )
                    },
                    label = { Text(stringResource(R.string.browse_my)) },
                    colors = itemColors
                )
            }
        }
    }
}

@Composable
private fun BrowserBottomNavigation(
    selected: PrimaryRoot,
    downloadActivity: DownloadActivitySummary,
    onHome: () -> Unit,
    onLibraries: () -> Unit,
    onSearch: () -> Unit,
    onMy: () -> Unit
) {
    val colorEink = LocalColorEinkTheme.current
    val downloadStatus = downloadActivityStatusText(downloadActivity)
    val itemColors = if (colorEink) {
        NavigationBarItemDefaults.colors(
            selectedIconColor = Color.White,
            selectedTextColor = MaterialTheme.colorScheme.onSurface,
            indicatorColor = MainNavigationSelectedColor,
            unselectedIconColor = MaterialTheme.colorScheme.onSurface,
            unselectedTextColor = MaterialTheme.colorScheme.onSurface,
            disabledIconColor = MaterialTheme.colorScheme.outline,
            disabledTextColor = MaterialTheme.colorScheme.outline
        )
    } else {
        NavigationBarItemDefaults.colors(
            selectedIconColor = Color.White,
            selectedTextColor = MaterialTheme.colorScheme.onSurface,
            indicatorColor = MainNavigationSelectedColor
        )
    }
    NavigationBar(
        modifier = Modifier.testTag("browser_bottom_navigation"),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        NavigationBarItem(
            modifier = Modifier.testTag("browser_navigation_home"),
            selected = selected == PrimaryRoot.HOME,
            onClick = onHome,
            icon = { Icon(Icons.Default.Home, contentDescription = null) },
            label = { Text(stringResource(R.string.browse_home), maxLines = 1) },
            colors = itemColors
        )
        NavigationBarItem(
            modifier = Modifier.testTag("browser_navigation_libraries"),
            selected = selected == PrimaryRoot.LIBRARIES,
            onClick = onLibraries,
            icon = { Icon(Icons.Default.LocalLibrary, contentDescription = null) },
            label = { Text(stringResource(R.string.browse_library), maxLines = 1) },
            colors = itemColors
        )
        NavigationBarItem(
            modifier = Modifier.testTag("browser_navigation_search"),
            selected = selected == PrimaryRoot.SEARCH,
            onClick = onSearch,
            icon = { Icon(Icons.Default.Search, contentDescription = null) },
            label = { Text(stringResource(R.string.browse_search), maxLines = 1) },
            colors = itemColors
        )
        NavigationBarItem(
            modifier = Modifier
                .testTag("browser_navigation_my")
                .semantics {
                    downloadStatus?.let { stateDescription = it }
                },
            selected = selected == PrimaryRoot.ME,
            onClick = onMy,
            icon = {
                DownloadActivityBadgeIcon(
                    icon = Icons.Default.Person,
                    contentDescription = null,
                    summary = downloadActivity,
                    colorEink = colorEink
                )
            },
            label = { Text(stringResource(R.string.browse_my)) },
            colors = itemColors
        )
    }
}

@Composable
private fun DownloadActivityBadgeIcon(
    icon: ImageVector,
    contentDescription: String?,
    summary: DownloadActivitySummary,
    colorEink: Boolean
) {
    BadgedBox(
        badge = {
            if (summary.hasActivity) {
                val badgeColor = when {
                    summary.hasAttention -> MaterialTheme.colorScheme.error
                    colorEink -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.primary
                }
                Badge(containerColor = badgeColor)
            }
        }
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}

@Composable
private fun downloadActivityStatusText(summary: DownloadActivitySummary): String? {
    val downloading = if (summary.activeCount > 0) {
        stringResource(R.string.browse_downloading_count, summary.activeCount)
    } else {
        null
    }
    val waiting = if (summary.waitingCount > 0) {
        stringResource(R.string.browse_waiting_count, summary.waitingCount)
    } else {
        null
    }
    val attention = if (summary.attentionCount > 0) {
        stringResource(R.string.browse_failed_count, summary.attentionCount)
    } else {
        null
    }
    return listOfNotNull(downloading, waiting, attention)
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" · ")
}

private data class MyPageEntry(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val testTag: String,
    val supportingText: String? = null,
    val supportingTextIsError: Boolean = false
)

private data class MyPageSection(
    val title: String,
    val entries: List<MyPageEntry>,
    val testTag: String
)

@Composable
private fun MyPageScreen(
    modifier: Modifier,
    downloadActivity: DownloadActivitySummary,
    seriesAvailable: Boolean,
    authorsAvailable: Boolean,
    annotationsAvailable: Boolean,
    statisticsAvailable: Boolean,
    achievementsAvailable: Boolean,
    sessionActionLabel: String,
    onCollections: () -> Unit,
    onSeries: () -> Unit,
    onAuthors: () -> Unit,
    onAnnotations: () -> Unit,
    onLocalBooks: () -> Unit,
    onStatistics: () -> Unit,
    onAchievements: () -> Unit,
    onOptions: () -> Unit,
    onFaq: () -> Unit,
    onAbout: () -> Unit,
    onChangeServer: () -> Unit,
    onForgetSavedLoginCredentials: () -> Unit,
    onSessionAction: () -> Unit,
    onOfflineSignOut: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var showDeleteSavedPasswords by rememberSaveable { mutableStateOf(false) }
    val tabletLayoutEnabled = TabletLayout.state.enabled
    val downloadStatus = downloadActivityStatusText(downloadActivity)
    val contentEntries = buildList {
        add(
            MyPageEntry(
                label = stringResource(R.string.browse_downloads),
                icon = Icons.Default.DownloadForOffline,
                onClick = onLocalBooks,
                testTag = "my-page-downloads",
                supportingText = downloadStatus,
                supportingTextIsError = downloadActivity.hasAttention
            )
        )
        add(
            MyPageEntry(
                label = stringResource(R.string.browse_collections),
                icon = Icons.Default.CollectionsBookmark,
                onClick = onCollections,
                testTag = "my-page-collections"
            )
        )
        if (seriesAvailable) {
            add(
                MyPageEntry(
                    label = stringResource(R.string.browse_series),
                    icon = Icons.Default.CollectionsBookmark,
                    onClick = onSeries,
                    testTag = "my-page-series"
                )
            )
        }
        if (authorsAvailable) {
            add(
                MyPageEntry(
                    label = stringResource(R.string.browse_authors),
                    icon = Icons.Default.Groups,
                    onClick = onAuthors,
                    testTag = "my-page-authors"
                )
            )
        }
        if (annotationsAvailable) {
            add(
                MyPageEntry(
                    label = stringResource(R.string.browse_annotations),
                    icon = Icons.Default.Highlight,
                    onClick = onAnnotations,
                    testTag = "my-page-annotations"
                )
            )
        }
    }
    val activityEntries = buildList {
        if (statisticsAvailable) {
            add(
                MyPageEntry(
                    label = stringResource(R.string.browse_statistics),
                    icon = Icons.Default.Insights,
                    onClick = onStatistics,
                    testTag = "my-page-statistics"
                )
            )
        }
        if (achievementsAvailable) {
            add(
                MyPageEntry(
                    label = stringResource(R.string.browse_achievements),
                    icon = Icons.Default.EmojiEvents,
                    onClick = onAchievements,
                    testTag = "my-page-achievements"
                )
            )
        }
    }
    val appEntries = listOf(
        MyPageEntry(
            label = stringResource(R.string.browse_options),
            icon = Icons.Default.Settings,
            onClick = onOptions,
            testTag = "my-page-options"
        ),
        MyPageEntry(
            label = stringResource(R.string.browse_faq),
            icon = Icons.AutoMirrored.Filled.HelpOutline,
            onClick = onFaq,
            testTag = "my-page-faq"
        ),
        MyPageEntry(
            label = stringResource(R.string.browse_about),
            icon = Icons.Default.Info,
            onClick = onAbout,
            testTag = "my-page-about"
        )
    )
    val accountEntries = listOfNotNull(
        MyPageEntry(
            label = stringResource(R.string.common_change_server),
            icon = Icons.Default.SwapHoriz,
            onClick = onChangeServer,
            testTag = "my-page-change-server"
        ),
        MyPageEntry(
            label = stringResource(R.string.account_delete_saved_passwords),
            icon = Icons.Default.Lock,
            onClick = { showDeleteSavedPasswords = true },
            testTag = "my-page-delete-saved-passwords"
        ),
        MyPageEntry(
            label = sessionActionLabel,
            icon = Icons.AutoMirrored.Filled.ExitToApp,
            onClick = onSessionAction,
            testTag = "my-page-session-action"
        ),
        onOfflineSignOut?.let { signOut ->
            MyPageEntry(
                label = stringResource(R.string.browse_log_out),
                icon = Icons.AutoMirrored.Filled.ExitToApp,
                onClick = signOut,
                testTag = "my-page-offline-sign-out"
            )
        }
    )
    val sections = buildList {
        add(
            MyPageSection(
                stringResource(R.string.browse_my_content_section),
                contentEntries,
                "content"
            )
        )
        if (activityEntries.isNotEmpty()) {
            add(
                MyPageSection(
                    stringResource(R.string.browse_my_activity_section),
                    activityEntries,
                    "activity"
                )
            )
        }
        add(MyPageSection(stringResource(R.string.browse_my_app_section), appEntries, "app"))
        add(MyPageSection(stringResource(R.string.browse_my_account_section), accountEntries, "account"))
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = if (tabletLayoutEnabled) Alignment.TopStart else Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = (
                if (tabletLayoutEnabled) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxHeight()
                        .widthIn(max = 840.dp)
                        .fillMaxWidth()
                }
                ).testTag("my-page"),
            contentPadding = PaddingValues(
                horizontal = 16.dp,
                vertical = 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.browse_my_summary),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            items(sections, key = { it.testTag }) { section ->
                MyPageSectionTiles(
                    section = section,
                    modifier = Modifier.testTag("my-page-section-${section.testTag}")
                )
            }
        }
    }

    if (showDeleteSavedPasswords) {
        AlertDialog(
            onDismissRequest = { showDeleteSavedPasswords = false },
            title = { Text(stringResource(R.string.account_delete_saved_passwords_confirm_title)) },
            text = { Text(stringResource(R.string.account_delete_saved_passwords_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteSavedPasswords = false
                        onForgetSavedLoginCredentials()
                        Toast.makeText(
                            context,
                            R.string.account_delete_saved_passwords_deleted,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    Text(stringResource(R.string.account_delete_saved_passwords_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSavedPasswords = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
private fun MyPageSectionTiles(
    section: MyPageSection,
    modifier: Modifier = Modifier
) {
    val minTileWidth = 104.dp
    val tileSpacing = 4.dp
    val sectionSpacing = 16.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(sectionSpacing)
    ) {
        Text(
            text = section.title,
            modifier = Modifier.padding(bottom = 2.dp),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall
        )
        BoxWithConstraints {
            val columnCount = maxOf(
                1,
                ((maxWidth + tileSpacing) / (minTileWidth + tileSpacing)).toInt()
            )
            val tileWidth = (maxWidth - tileSpacing * (columnCount - 1)) / columnCount

            Column(verticalArrangement = Arrangement.spacedBy(tileSpacing)) {
                section.entries.chunked(columnCount).forEach { rowEntries ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(tileSpacing)
                    ) {
                        rowEntries.forEach { entry ->
                            Surface(
                                modifier = Modifier
                                    .width(tileWidth)
                                    .heightIn(min = 72.dp)
                                    .testTag(entry.testTag)
                                    .clickable(role = Role.Button, onClick = entry.onClick),
                                shape = MaterialTheme.shapes.medium,
                                color = Color.Transparent
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = entry.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(26.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = entry.label,
                                            textAlign = TextAlign.Center,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        entry.supportingText?.let { text ->
                                            Text(
                                                text = text,
                                                textAlign = TextAlign.Center,
                                                color = if (entry.supportingTextIsError) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                style = MaterialTheme.typography.bodySmall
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
}

@Composable
internal fun SearchLayerContent(
    query: String,
    onQueryChange: (String) -> Unit,
    recentSearches: List<String> = emptyList(),
    onRecentSearchSelected: (String) -> Unit = onQueryChange,
    onSearchSubmitted: (String) -> Unit = {},
    onRecentSearchRemoved: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    books: List<BookSummary>,
    isSearching: Boolean,
    state: BrowserState,
    modifier: Modifier,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onDownload: (BookSummary) -> Unit,
    onCancelDownload: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    onClearFailedDownload: (BookSummary) -> Unit = {}
) {
    Column(modifier = modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("catalog-search-field"),
            placeholder = { Text(stringResource(R.string.browse_search_placeholder)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.browse_clear_search))
                    }
                }
            } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearchSubmitted(query) }),
            shape = MaterialTheme.shapes.extraLarge
        )
        if (query.isBlank()) {
            if (recentSearches.isEmpty()) {
                Text(
                    stringResource(R.string.browse_search_summary),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                RecentSearchesContent(
                    searches = recentSearches,
                    modifier = Modifier.weight(1f),
                    onSearchSelected = onRecentSearchSelected,
                    onSearchRemoved = onRecentSearchRemoved,
                    onClear = onClearRecentSearches
                )
            }
        } else {
            SearchResults(
                books = books,
                state = state,
                modifier = Modifier.weight(1f),
                isSearching = isSearching,
                coverLoader = coverLoader,
                onBookSelected = onBookSelected,
                onDownload = onDownload,
                onCancelDownload = onCancelDownload,
                onDeleteLocalCopy = onDeleteLocalCopy,
                onMarkAsRead = onMarkAsRead,
                onMarkAsUnread = onMarkAsUnread,
                onMarkAsStatus = onMarkAsStatus,
                onClearFailedDownload = onClearFailedDownload
            )
        }
    }
}

@Composable
private fun RecentSearchesContent(
    searches: List<String>,
    modifier: Modifier = Modifier,
    onSearchSelected: (String) -> Unit,
    onSearchRemoved: (String) -> Unit,
    onClear: () -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                stringResource(R.string.browse_recent_searches),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 4.dp)
            )
            TextButton(onClick = onClear, modifier = Modifier.testTag("clear-recent-searches")) {
                Text(stringResource(R.string.browse_clear_recent_searches))
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            items(searches, key = { "recent-search-$it" }) { search ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f).clickable { onSearchSelected(search) }
                            .padding(start = 20.dp, top = 4.dp, bottom = 4.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            search,
                            modifier = Modifier.weight(1f).padding(start = 16.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { onSearchRemoved(search) },
                        modifier = Modifier.testTag("remove-recent-search-$search")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.browse_remove_recent_search, search)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryPickerScreen(
    state: BrowserState,
    modifier: Modifier,
    onLibrarySelected: (String) -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(stringResource(R.string.browse_choose_library), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.browse_choose_library_summary),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (state.isLoadingLibraries) {
            item { LoadingFeedRow(stringResource(R.string.browse_loading_libraries)) }
        }
        if (!state.isLoadingLibraries && state.libraries.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.browse_no_libraries_found),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(state.libraries, key = { "library-picker-${it.id}" }) { library ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !state.isLoadingBooks) { onLibrarySelected(library.id) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(library.name, style = MaterialTheme.typography.titleMedium)
                    library.description?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesCatalogScreen(
    catalogScope: Pair<String, String?>,
    sessionGeneration: Int = 0,
    query: String,
    initialFilter: SeriesCatalogFilter,
    persistenceKey: String,
    appPreferences: AppPreferences,
    onAppPreferencesChange: (AppPreferences) -> Unit,
    libraryOptions: List<LibrarySummary>,
    books: List<BookSummary> = emptyList(),
    loadAllPages: Boolean = true,
    showJumpRail: Boolean = true,
    enablePagination: Boolean = true,
    cacheRevision: Long = 0L,
    seriesCountHint: Int? = null,
    initialLoadIncludeCounts: Boolean = true,
    showSeriesCounts: Boolean = true,
    showLibraryFilter: Boolean = true,
    initialCatalogPage: Int = 0,
    modifier: Modifier,
    loader: suspend (SeriesCatalogFilter, Int) -> SeriesCatalogPage,
    imageLoader: suspend (String) -> ByteArray?,
    bookDetailLoader: suspend (BookSummary) -> BookDetailInfo? = { null },
    seriesDetailLoader: (suspend (String, String?) -> SeriesDetailInfo?)? = null,
    onBulkDownload: ((String, List<BookSummary>) -> Unit)? = null,
    onDeleteLocalCopies: ((List<BookSummary>) -> Unit)? = null,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)? = null,
    onSeriesSelected: ((SeriesSummary) -> Unit)?
): Unit = key(catalogScope, sessionGeneration, persistenceKey) {
    val lockedFilter = appPreferences.lockedSeriesFilters[persistenceKey]
        ?.let(::seriesCatalogFilterFromStorage)
    val initialActiveFilter = (lockedFilter ?: initialFilter).copy(query = query.takeIf { it.isNotBlank() })
    val initialCacheKey = SeriesCatalogUiCacheKey(
        serverUrl = catalogScope.first,
        profileId = catalogScope.second,
        sessionGeneration = sessionGeneration,
        persistenceKey = persistenceKey,
        filter = initialActiveFilter,
        loadAllPages = loadAllPages,
        cacheRevision = cacheRevision
    )
    val initialCachedCatalog = remember(initialCacheKey) { seriesCatalogUiCache.get(initialCacheKey) }
    var items by remember(query, initialFilter, cacheRevision) {
        mutableStateOf(initialCachedCatalog?.items.orEmpty())
    }
    var jumpIndexItems by remember(query, initialFilter, cacheRevision) {
        mutableStateOf(initialCachedCatalog?.jumpIndex ?: initialCachedCatalog?.items.orEmpty())
    }
    var hasProviderJumpIndex by remember(query, initialFilter, cacheRevision) {
        mutableStateOf(initialCachedCatalog?.jumpIndex != null)
    }
    var total by remember(query, initialFilter, cacheRevision) {
        mutableStateOf(initialCachedCatalog?.total ?: initialCachedCatalog?.items?.size ?: 0)
    }
    var isLoading by remember(query, initialFilter, cacheRevision) {
        mutableStateOf(initialCachedCatalog == null)
    }
    var isRefreshing by remember(query, initialFilter) { mutableStateOf(false) }
    var loadError by remember(query, initialFilter) { mutableStateOf(false) }
    var reloadKey by remember(query, initialFilter) { mutableIntStateOf(0) }
    var nextPage by remember(query, initialFilter, cacheRevision) { mutableIntStateOf(1) }
    var seriesPageSize by remember(query, initialFilter, cacheRevision) {
        mutableIntStateOf(initialCachedCatalog?.size ?: 20)
    }
    var hasMorePages by remember(query, initialFilter, cacheRevision) {
        mutableStateOf(
            initialCachedCatalog?.let { cached ->
                enablePagination &&
                    !loadAllPages &&
                    cached.items.isNotEmpty() &&
                    cached.items.size >= (cached.size ?: 0)
            } == true
        )
    }
    var isLoadingMore by remember(query, initialFilter) { mutableStateOf(false) }
    var filter by remember(query, initialFilter) {
        mutableStateOf(
            (lockedFilter ?: initialFilter).copy(query = query.takeIf { it.isNotBlank() })
        )
    }
    var showFilter by rememberSaveable(query, initialFilter) { mutableStateOf(false) }
    var showSort by rememberSaveable(query, initialFilter) { mutableStateOf(false) }
    var selectedSeriesIds by remember(query, initialFilter, cacheRevision) { mutableStateOf<Set<String>>(emptySet()) }
    val selectedSeries = remember(items, selectedSeriesIds) { selectSeriesItems(items, selectedSeriesIds) }
    LaunchedEffect(items, selectedSeriesIds) {
        val validIds = items.mapTo(mutableSetOf(), ::seriesCatalogItemKey)
        val retained = selectedSeriesIds.intersect(validIds)
        if (retained != selectedSeriesIds) selectedSeriesIds = retained
    }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val navigationMotionDisabled = LocalNavigationMotionDisabled.current
    suspend fun resolveSelectedSeriesBooks(): List<BookSummary> = selectedSeries
        .flatMap { series ->
            seriesDetailLoader?.invoke(series.id, series.libraryId)?.books
                ?.takeIf { it.isNotEmpty() }
                ?: books.filter { book ->
                    book.seriesId == series.id || book.seriesName.equals(series.name, ignoreCase = true)
                }
        }
        .distinctBy { it.id }
    var showSeriesFileSelection by remember(query, initialFilter) { mutableStateOf(false) }
    var seriesFileSelectionCandidates by remember(query, initialFilter) {
        mutableStateOf<List<BookSummary>?>(null)
    }
    var seriesSelectedFileIds by remember(query, initialFilter) { mutableStateOf<Set<String>>(emptySet()) }
    var pendingSeriesLocalDeletes by remember(query, initialFilter) {
        mutableStateOf<List<BookSummary>?>(null)
    }
    val activeSeriesFileSelectionCandidates = seriesFileSelectionCandidates.orEmpty()

    suspend fun loadCatalogFromLoader(activeFilter: SeriesCatalogFilter): SeriesCatalogPage =
        UiCacheForegroundLoads.run {
            withContext(Dispatchers.IO) {
                if (loadAllPages) {
                    loadCompleteSeriesCatalog { page ->
                        loader(activeFilter.copy(includeCounts = activeFilter.includeCounts && initialLoadIncludeCounts), page)
                    }
                } else {
                    loader(
                        activeFilter.copy(includeCounts = activeFilter.includeCounts && initialLoadIncludeCounts),
                        initialCatalogPage
                    )
                }
            }
        }

            fun normalizeCatalogForDisplay(
            catalog: SeriesCatalogPage,
            activeFilter: SeriesCatalogFilter
            ): SeriesCatalogPage = catalog.copy(
            items = sortSeriesCatalogItems(catalog.items, activeFilter),
            jumpIndex = null
            )

    LaunchedEffect(query, filter, initialCacheKey) {
        loadError = false
        if (query.isNotBlank()) delay(300)
        val activeFilter = filter.copy(query = query.takeIf { it.isNotBlank() })
        val cacheKey = SeriesCatalogUiCacheKey(
            serverUrl = catalogScope.first,
            profileId = catalogScope.second,
            sessionGeneration = sessionGeneration,
            persistenceKey = persistenceKey,
            filter = activeFilter,
            loadAllPages = loadAllPages,
            cacheRevision = cacheRevision
        )
        val cachedCatalog = seriesCatalogUiCache.get(cacheKey)
        if (cachedCatalog != null) {
            items = cachedCatalog.items
            jumpIndexItems = cachedCatalog.jumpIndex ?: cachedCatalog.items
            hasProviderJumpIndex = cachedCatalog.jumpIndex != null
            total = cachedCatalog.total ?: cachedCatalog.items.size
            nextPage = 1
            seriesPageSize = cachedCatalog.size ?: seriesPageSize
            hasMorePages = enablePagination &&
                !loadAllPages &&
                cachedCatalog.items.isNotEmpty() &&
                cachedCatalog.items.size >= (cachedCatalog.size ?: 0)
            isLoading = false
        } else {
            isLoading = true
            items = emptyList()
            jumpIndexItems = emptyList()
            hasProviderJumpIndex = false
            total = 0
        }
        gridState.scrollToItem(0)
        val catalog = try {
            loadCatalogFromLoader(activeFilter.copy(includeCounts = initialLoadIncludeCounts))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
        if (catalog != null) {
            val displayCatalog = normalizeCatalogForDisplay(catalog, activeFilter)
            items = displayCatalog.items
            jumpIndexItems = displayCatalog.items
            hasProviderJumpIndex = false
            total = displayCatalog.total ?: total.takeIf { it > 0 } ?: displayCatalog.items.size
            nextPage = 1
            seriesPageSize = displayCatalog.size ?: seriesPageSize
            hasMorePages = enablePagination && !loadAllPages && displayCatalog.items.size >= (displayCatalog.size ?: 0) && displayCatalog.items.isNotEmpty()
            seriesCatalogUiCache.put(cacheKey, displayCatalog)
        } else {
            loadError = items.isEmpty()
        }
        isLoading = false
    }
    LaunchedEffect(reloadKey) {
        if (reloadKey == 0) return@LaunchedEffect
        try {
            val activeFilter = filter.copy(query = query.takeIf { it.isNotBlank() })
            val catalog = loadCatalogFromLoader(activeFilter)
            val displayCatalog = normalizeCatalogForDisplay(catalog, activeFilter)
            if (catalog.items.isNotEmpty() || items.isEmpty()) {
                items = displayCatalog.items
                jumpIndexItems = displayCatalog.items
                hasProviderJumpIndex = false
                total = displayCatalog.total ?: total.takeIf { it > 0 } ?: displayCatalog.items.size
                nextPage = 1
                seriesPageSize = displayCatalog.size ?: seriesPageSize
                hasMorePages = enablePagination && !loadAllPages && displayCatalog.items.size >= (displayCatalog.size ?: 0) && displayCatalog.items.isNotEmpty()
            }
            seriesCatalogUiCache.put(
                SeriesCatalogUiCacheKey(
                    serverUrl = catalogScope.first,
                    profileId = catalogScope.second,
                    sessionGeneration = sessionGeneration,
                    persistenceKey = persistenceKey,
                    filter = activeFilter,
                    loadAllPages = loadAllPages,
                    cacheRevision = cacheRevision
                ),
                displayCatalog
            )
        } finally {
            isRefreshing = false
        }
    }
    val onRefresh: () -> Unit = {
        if (!isRefreshing && !isLoading) {
            isRefreshing = true
            reloadKey += 1
        }
    }
    suspend fun loadNextPage(includeCounts: Boolean = true): Boolean {
        if (!enablePagination || loadAllPages || !hasMorePages || isLoading || isLoadingMore) return false
        isLoadingMore = true
        return try {
            val activeFilter = filter.copy(
                query = query.takeIf { it.isNotBlank() },
                includeCounts = includeCounts
            )
            val catalog = runCatching {
                UiCacheForegroundLoads.run { loader(activeFilter, nextPage) }
            }.getOrNull() ?: return false
            items = (items + catalog.items).distinctBy { it.id }
            total = catalog.total ?: total.takeIf { it > 0 } ?: items.size
            seriesPageSize = catalog.size ?: seriesPageSize
            nextPage += 1
            hasMorePages = catalog.items.size >= (catalog.size ?: 0) && catalog.items.isNotEmpty()
            catalog.items.isNotEmpty()
        } finally {
            isLoadingMore = false
        }
    }
    LaunchedEffect(loadAllPages, filter, hasMorePages) {
        if (!enablePagination || loadAllPages) return@LaunchedEffect
        snapshotFlow {
            val layout = gridState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to layout.totalItemsCount
        }
            .distinctUntilChanged()
            .filter { (lastVisible, totalItems) ->
                hasMorePages && totalItems > 0 && lastVisible >= totalItems - 6
            }
            .collect { loadNextPage() }
    }
    suspend fun jumpToSeriesIndex(index: Int) {
        val targetLabel = jumpIndexItems.getOrNull(index)?.let { libraryJumpLabel(it.name) }
        if (index < items.size) {
            val localIndex = targetLabel?.let { label -> items.indexOfFirst { libraryJumpLabel(it.name) == label } }
                ?.takeIf { it >= 0 } ?: index
            if (navigationMotionDisabled) gridState.scrollToItem(localIndex) else gridState.animateScrollToItem(localIndex)
            return
        }
        var targetPage = (index / seriesPageSize.coerceAtLeast(1)).coerceAtLeast(0)
        val activeFilter = filter.copy(query = query.takeIf { it.isNotBlank() }, includeCounts = false)
        suspend fun loadSummaryPage(page: Int): SeriesCatalogPage? =
            runCatching { loader(activeFilter, page) }.getOrNull()
        var catalog = loadSummaryPage(targetPage) ?: return
        if (targetLabel != null && catalog.items.none { libraryJumpLabel(it.name) == targetLabel }) {
            val next = loadSummaryPage(targetPage + 1)
            if (next?.items?.any { libraryJumpLabel(it.name) == targetLabel } == true) {
                targetPage += 1
                catalog = next
            }
        }
        if (catalog.items.isEmpty()) return
        items = catalog.items
        seriesPageSize = catalog.size ?: seriesPageSize
        nextPage = targetPage + 1
        hasMorePages = catalog.items.size >= (catalog.size ?: 0) && catalog.items.isNotEmpty()
        val localIndex = targetLabel?.let { label -> catalog.items.indexOfFirst { libraryJumpLabel(it.name) == label } }
            ?.takeIf { it >= 0 }
            ?: (index % seriesPageSize.coerceAtLeast(1)).coerceIn(0, catalog.items.lastIndex)
        if (navigationMotionDisabled) gridState.scrollToItem(localIndex) else gridState.animateScrollToItem(localIndex)
        scope.launch {
            val countFilter = filter.copy(query = query.takeIf { it.isNotBlank() }, includeCounts = true)
            val enriched = runCatching { loader(countFilter, targetPage) }.getOrNull() ?: return@launch
            val enrichedById = enriched.items.associateBy { it.id }
            items = items.map { enrichedById[it.id] ?: it }
        }
    }

    suspend fun jumpToSeriesLabel(target: Char) {
        if (loadAllPages) return
        var targetPage = if (items.any { libraryJumpLabel(it.name) == target }) 0 else -1
        while (targetPage < 0 && hasMorePages) {
            val pageToLoad = nextPage
            if (!loadNextPage(includeCounts = false)) break
            if (items.any { libraryJumpLabel(it.name) == target }) targetPage = pageToLoad
        }
        if (targetPage < 0) return
        val pagesToEnrich = (targetPage - 1..targetPage + 1).filter { it >= 0 && it < nextPage }
        pagesToEnrich.forEach { page ->
            val enriched = runCatching {
                loader(filter.copy(includeCounts = true), page)
            }.getOrNull() ?: return@forEach
            val enrichedById = enriched.items.associateBy { it.id }
            items = items.map { enrichedById[it.id] ?: it }
        }
        val index = items.indexOfFirst { libraryJumpLabel(it.name) == target }
        if (index >= 0) {
            if (navigationMotionDisabled) gridState.scrollToItem(index) else gridState.animateScrollToItem(index)
        }
    }
    val sourceItems = items
    val seriesDownloadScopeLabel = stringResource(R.string.browse_this_series)
    val hasLocalBooks = books.isNotEmpty()
    var projection by remember(query, initialFilter, filter) { mutableStateOf<SeriesCatalogProjection?>(null) }
    LaunchedEffect(query, initialFilter, filter, sourceItems, books) {
        projection = if (sourceItems.isEmpty() || !hasLocalBooks) null
        else projectSeriesCatalog(sourceItems, books)
    }
    val jumpTargets = remember(jumpIndexItems, filter.sort, filter.direction, isLoading) {
        if (!isLoading && filter.sort == SeriesSortOption.NAME) {
            buildSeriesJumpTargets(jumpIndexItems, filter.direction)
        } else {
            emptyList()
        }
    }

    val hasJumpRail = showJumpRail && !isLoading && (jumpTargets.isNotEmpty() || (!loadAllPages && sourceItems.isNotEmpty()))
    val exactSkeletonCount = seriesCountHint?.takeIf { it > 0 }
    val showInitialSkeleton = rememberDelayedSkeletonVisible(
        isLoading = isLoading && sourceItems.isEmpty() && exactSkeletonCount != null
    )
    val showUnknownLoading = rememberDelayedSkeletonVisible(
        isLoading = isLoading && sourceItems.isEmpty() && seriesCountHint == null
    )
    if (showSeriesFileSelection) {
        SeriesFileSelectionDialog(
            candidates = activeSeriesFileSelectionCandidates,
            bookDetailLoader = bookDetailLoader,
            selectedFileIds = seriesSelectedFileIds,
            onSelectedFileIdsChange = { seriesSelectedFileIds = it },
            onDismissRequest = {
                showSeriesFileSelection = false
                seriesFileSelectionCandidates = null
            },
            onConfirm = { selection ->
                showSeriesFileSelection = false
                seriesFileSelectionCandidates = null
                if (selection.isNotEmpty()) {
                    onBulkDownload?.invoke(seriesDownloadScopeLabel, selection)
                    selectedSeriesIds = emptySet()
                }
            },
            title = stringResource(R.string.browse_select_downloads),
            confirmLabel = R.string.common_continue
        )
    }
    pendingSeriesLocalDeletes?.let { booksToDelete ->
        AlertDialog(
            onDismissRequest = { pendingSeriesLocalDeletes = null },
            title = {
                Text(
                    if (booksToDelete.size == 1) {
                        stringResource(R.string.browse_delete_local_copy_title)
                    } else {
                        stringResource(R.string.browse_delete_local_copies_title, booksToDelete.size)
                    }
                )
            },
            text = { Text(stringResource(R.string.browse_delete_files_full_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingSeriesLocalDeletes = null
                        onDeleteLocalCopies?.invoke(booksToDelete)
                        selectedSeriesIds = emptySet()
                    },
                    modifier = Modifier.testTag("confirm-delete-series-catalog-local-copies")
                ) { Text(stringResource(R.string.browse_delete_local)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingSeriesLocalDeletes = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
    PullToRefreshLayout(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("series_catalog_pull_to_refresh")
    ) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("series_catalog_toolbar")
                .padding(
                    start = CATALOG_GRID_PADDING,
                    top = CATALOG_GRID_PADDING,
                    end = CATALOG_GRID_PADDING
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectedSeries.isNotEmpty()) {
                SeriesSelectionToolbar(
                    selectedCount = selectedSeries.size,
                    totalCount = sourceItems.size,
                    onSelectAll = { selectedSeriesIds = sourceItems.mapTo(linkedSetOf(), ::seriesCatalogItemKey) },
                    onMarkAsStatus = onMarkAsStatus?.let { mark ->
                        { status ->
                            scope.launch {
                                resolveSelectedSeriesBooks().forEach { book -> mark(book, status) }
                                selectedSeriesIds = emptySet()
                            }
                        }
                    },
                    onDownloadSelected = onBulkDownload?.let {
                        {
                            scope.launch {
                                val candidates = seriesSelectableFiles(resolveSelectedSeriesBooks())
                                if (candidates.isNotEmpty()) {
                                    seriesFileSelectionCandidates = candidates
                                    seriesSelectedFileIds = defaultSeriesFileSelection(candidates)
                                    showSeriesFileSelection = true
                                }
                            }
                        }
                    },
                    onDeleteLocalCopies = onDeleteLocalCopies?.let { delete ->
                        {
                            scope.launch {
                                val localBooks = resolveSelectedSeriesBooks().filter {
                                    it.isDownloaded || !it.localPath.isNullOrBlank()
                                }
                                if (localBooks.isNotEmpty()) {
                                    delete(seriesSelectableFiles(localBooks))
                                } else {
                                    selectedSeriesIds = emptySet()
                                }
                            }
                        }
                    },
                    onClearSelection = { selectedSeriesIds = emptySet() }
                )
            } else {
                Text(
                    if (total > 0) {
                        stringResource(R.string.browse_series_count, total)
                    } else {
                        stringResource(R.string.browse_browse_every_series)
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    LibraryBooksFilterAndCollapse(
                        filterActive = filter.isActive,
                        onFilterClick = { showFilter = true },
                        sortActive = filter.sort != SeriesSortOption.NAME || filter.direction != SortDirection.ASCENDING,
                        onSortClick = { showSort = true },
                        showSeriesCollapse = false,
                        seriesCollapsed = false,
                        onToggleSeriesCollapse = {}
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = LocalLibraryCardSize.current.gridMinSize),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = CATALOG_GRID_PADDING,
                top = CATALOG_GRID_PADDING,
                end = catalogGridEndPadding(hasJumpRail),
                bottom = CATALOG_GRID_PADDING
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
        if (showInitialSkeleton) {
            items(exactSkeletonCount ?: 0, key = { "catalog-series-skeleton-$it" }) { index ->
                SeriesCatalogSkeletonCard(
                    modifier = Modifier.testTag("series_catalog_skeleton_$index")
                )
            }
        }
        if (showUnknownLoading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                CatalogLoadingPlaceholder(
                    modifier = Modifier.fillMaxWidth().height(140.dp)
                )
            }
        }
        if (sourceItems.isEmpty() && (seriesCountHint == 0 || !isLoading)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    if (loadError) {
                        stringResource(R.string.browse_series_load_failed)
                    } else {
                        stringResource(R.string.browse_no_series)
                    },
                    color = if (loadError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(sourceItems.size, key = { "catalog-series-${seriesCatalogItemKey(sourceItems[it])}" }) { index ->
            val source = sourceItems[index]
            val series = if (hasLocalBooks) projection?.displayItem(index, source) ?: source else source
            val seriesKey = seriesCatalogItemKey(series)
            val selected = seriesKey in selectedSeriesIds
            val selectionColor = MaterialTheme.colorScheme.primary
            val selectModifier = Modifier.combinedClickable(
                onClick = {
                    if (selectedSeriesIds.isNotEmpty()) {
                        selectedSeriesIds = toggledSeriesSelection(selectedSeriesIds, seriesKey)
                    } else {
                        onSeriesSelected?.invoke(series)
                    }
                },
                onLongClick = {
                    selectedSeriesIds = toggledSeriesSelection(selectedSeriesIds, series.id)
                }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = SERIES_CATALOG_CARD_BOTTOM_PADDING)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (selected) {
                                Modifier.drawWithContent {
                                    drawContent()
                                    val expansion = 4.dp.toPx()
                                    val stroke = 2.dp.toPx()
                                    drawRoundRect(
                                        color = selectionColor,
                                        topLeft = Offset(-expansion, 0f),
                                        size = Size(size.width + expansion * 2f, size.height),
                                        cornerRadius = CornerRadius(12.dp.toPx()),
                                        style = Stroke(width = stroke)
                                    )
                                }
                            } else {
                                Modifier
                            }
                        )
                        .testTag("series_card_$seriesKey")
                        .then(selectModifier)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                BookCardCoverSlot(
                    BookSummary(
                        libraryId = "",
                        id = series.id,
                        fileId = null,
                        title = series.name,
                        coverUrl = series.coverUrl,
                        coverAspectRatio = series.coverAspectRatio
                    ),
                    coverLoader = { imageLoader(series.coverUrl.orEmpty()) },
                    useBookAspectRatioForSlot = true
                )
                AvailableFormatsLabel(series.availableFormats, "series-format-label-$seriesKey")
                Text(series.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (series.authors.isNotEmpty()) {
                    Text(series.authors.joinToString(), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (showSeriesCounts) {
                    Text(
                        stringResource(R.string.browse_series_books_read, series.bookCount, series.readCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            }
            }
            }
            }
            if (hasJumpRail) {
            LibraryJumpRail(
            targets = jumpTargets,
            direction = filter.direction,
            activeLabel = activeCatalogJumpLabel(
                gridState.firstVisibleItemIndex,
                jumpTargets,
                sourceItems.getOrNull(gridState.firstVisibleItemIndex)?.let { libraryJumpLabel(it.name) }
            ),
            enabledLabels = if (!loadAllPages && !hasProviderJumpIndex) {
                catalogJumpRailLabels(filter.direction).toSet()
            } else {
                jumpTargets.map { it.first }.toSet()
            },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp, bottom = 12.dp),
                onJump = { index ->
                    scope.launch {
                        jumpToSeriesIndex(index)
                    }
                },
                onUnavailableJump = if (!loadAllPages && !hasProviderJumpIndex) {
                    { label -> scope.launch { jumpToSeriesLabel(label) } }
                } else null
            )
        }
        }
        }
    }

    if (showFilter) {
        SeriesFilterSheet(
            initial = filter,
            mode = SeriesFilterSheetMode.FILTER,
            showLibraryFilter = showLibraryFilter,
            initialLocked = appPreferences.lockedSeriesFilters.containsKey(persistenceKey),
            libraries = libraryOptions,
            onDismiss = { showFilter = false },
            onApply = { nextFilter, locked ->
                val nextFilters = appPreferences.lockedSeriesFilters.toMutableMap().apply {
                    if (locked) put(persistenceKey, nextFilter.toStorageValue()) else remove(persistenceKey)
                }
                onAppPreferencesChange(appPreferences.copy(lockedSeriesFilters = nextFilters))
                filter = nextFilter
                showFilter = false
            }
        )
    }
    if (showSort) {
        SeriesFilterSheet(
            initial = filter,
            mode = SeriesFilterSheetMode.SORT,
            showLibraryFilter = showLibraryFilter,
            initialLocked = appPreferences.lockedSeriesFilters.containsKey(persistenceKey),
            libraries = libraryOptions,
            onDismiss = { showSort = false },
            onApply = { nextFilter, locked ->
                val nextFilters = appPreferences.lockedSeriesFilters.toMutableMap().apply {
                    if (locked) put(persistenceKey, nextFilter.toStorageValue()) else remove(persistenceKey)
                }
                onAppPreferencesChange(appPreferences.copy(lockedSeriesFilters = nextFilters))
                filter = nextFilter
                showSort = false
            }
        )
    }
}

private enum class BookFilterSheetMode { FILTER, SORT }

private enum class SeriesFilterSheetMode { FILTER, SORT }

internal fun seriesCatalogShowsLibraryFilter(isLibraryScreen: Boolean): Boolean = !isLibraryScreen

internal fun seriesCatalogInitialRequestPage(isKavitaLibrary: Boolean): Int = if (isKavitaLibrary) -1 else 0

@Composable
private fun SeriesSelectionToolbar(
    selectedCount: Int,
    totalCount: Int,
    onSelectAll: () -> Unit,
    onMarkAsStatus: ((BookReadStatus) -> Unit)?,
    onDownloadSelected: (() -> Unit)?,
    onDeleteLocalCopies: (() -> Unit)?,
    onClearSelection: () -> Unit
) {
    var showStatusMenu by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth().testTag("series_selection_toolbar")) {
        Text(stringResource(R.string.browse_selected_count, selectedCount), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
        ) {
            IconButton(
                onClick = onSelectAll,
                enabled = selectedCount < totalCount,
                modifier = Modifier.testTag("series_select_all")
            ) {
                Icon(Icons.Default.SelectAll, contentDescription = stringResource(R.string.browse_select_all))
            }
            onMarkAsStatus?.let { mark ->
                Box {
                    IconButton(
                        onClick = { showStatusMenu = true },
                        modifier = Modifier.testTag("series_selection_mark_as")
                    ) {
                        Icon(Icons.Default.DoneAll, contentDescription = stringResource(R.string.browse_mark_as))
                    }
                    BookDetailReadingStatusMenu(
                        expanded = showStatusMenu,
                        currentStatus = null,
                        onDismissRequest = { showStatusMenu = false },
                        onStatusSelected = { status ->
                            mark(status)
                            showStatusMenu = false
                        }
                    )
                }
            }
            onDownloadSelected?.let { download ->
                IconButton(
                    onClick = download,
                    modifier = Modifier.testTag("series_selection_download_local")
                ) {
                    Icon(
                        Icons.Default.DownloadForOffline,
                        contentDescription = stringResource(R.string.browse_download_local)
                    )
                }
            }
            onDeleteLocalCopies?.let { delete ->
                IconButton(
                    onClick = delete,
                    modifier = Modifier.testTag("series_selection_delete_local")
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(R.string.browse_delete_local)
                    )
                }
            }
            IconButton(
                onClick = onClearSelection,
                modifier = Modifier.testTag("series_clear_selection")
            ) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.browse_clear_selection))
            }
        }
    }
}

internal fun bookFilterCriteriaActive(filter: BookBrowseFilter): Boolean =
    filter.title?.isNotBlank() == true ||
        filter.author?.isNotBlank() == true ||
        filter.series?.isNotBlank() == true ||
        filter.genre?.isNotBlank() == true ||
        filter.effectiveReadStatuses.any { it != BookReadFilter.ALL } ||
        filter.effectiveFormats.any { it != BookFormatFilter.ALL }

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun BookFilterSheet(
    initial: BookBrowseFilter,
    initialLocked: Boolean,
    onDismiss: () -> Unit,
    onApply: (BookBrowseFilter, Boolean) -> Unit,
    mode: BookFilterSheetMode = BookFilterSheetMode.FILTER
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    var locked by remember(initialLocked) { mutableStateOf(initialLocked) }
    val readStatusLabels = preferenceChoiceLabels(
        BookReadFilter.entries.toList(),
        BookReadFilter::labelRes
    )
    val formatLabels = preferenceChoiceLabels(
        BookFormatFilter.entries.toList(),
        BookFormatFilter::labelRes
    )
    val sortLabels = preferenceChoiceLabels(
        BookSortOption.entries.toList(),
        BookSortOption::labelRes
    )
    val directionLabels = preferenceChoiceLabels(
        SortDirection.entries.toList(),
        SortDirection::labelRes
    )
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(
                    if (mode == BookFilterSheetMode.SORT) {
                        R.string.browse_sort_books
                    } else {
                        R.string.browse_filter_books
                    }
                ),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                stringResource(
                    if (mode == BookFilterSheetMode.SORT) {
                        R.string.browse_sort_books_summary
                    } else {
                        R.string.browse_filter_books_summary
                    }
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (mode == BookFilterSheetMode.FILTER) {
            OutlinedTextField(
                value = draft.title.orEmpty(),
                onValueChange = { draft = draft.copy(title = it) },
                label = { Text(stringResource(R.string.browse_title_contains)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.author.orEmpty(),
                onValueChange = { draft = draft.copy(author = it) },
                label = { Text(stringResource(R.string.browse_author_contains)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.series.orEmpty(),
                onValueChange = { draft = draft.copy(series = it) },
                label = { Text(stringResource(R.string.browse_series_contains)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val wideEnoughForColumns = maxWidth >= 300.dp
                val readingStatusGroup: @Composable () -> Unit = {
                    Column {
                        Text(stringResource(R.string.browse_reading_status), style = MaterialTheme.typography.titleMedium)
                        CheckboxChoiceColumn(
                            options = BookReadFilter.entries,
                            selected = draft.effectiveReadStatuses,
                            label = { readStatusLabels.getValue(it) },
                            onSelected = { option ->
                                val next = toggleExclusiveFilterSelection(draft.effectiveReadStatuses, option, BookReadFilter.ALL)
                                draft = draft.copy(
                                    readStatus = next.singleOrNull() ?: BookReadFilter.ALL,
                                    readStatuses = next
                                )
                            }
                        )
                    }
                }
                val formatGroup: @Composable () -> Unit = {
                    Column {
                        Text(stringResource(R.string.browse_format), style = MaterialTheme.typography.titleMedium)
                        CheckboxChoiceColumn(
                            options = BookFormatFilter.entries,
                            selected = draft.effectiveFormats,
                            label = { formatLabels.getValue(it) },
                            onSelected = { option ->
                                val next = toggleExclusiveFilterSelection(draft.effectiveFormats, option, BookFormatFilter.ALL)
                                draft = draft.copy(
                                    format = next.singleOrNull() ?: BookFormatFilter.ALL,
                                    formats = next
                                )
                            }
                        )
                    }
                }
                if (wideEnoughForColumns) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(modifier = Modifier.weight(1f)) { readingStatusGroup() }
                        Column(modifier = Modifier.weight(1f)) { formatGroup() }
                    }
                } else {
                    Column {
                        readingStatusGroup()
                        formatGroup()
                    }
                }
            }
            }
            if (mode == BookFilterSheetMode.SORT) {
                Text(stringResource(R.string.browse_sort), style = MaterialTheme.typography.titleMedium)
                SortDropdown(
                    testTag = "browse-sort-dropdown",
                    options = BookSortOption.entries,
                    selected = draft.sort,
                    label = { sortLabels.getValue(it) },
                    onSelected = { draft = draft.copy(sort = it) }
                )
                if (draft.sort != BookSortOption.SERVER_DEFAULT) {
                    SortDropdown(
                        testTag = "browse-direction-dropdown",
                        options = SortDirection.entries,
                        selected = draft.direction,
                        label = { directionLabels.getValue(it) },
                        onSelected = { draft = draft.copy(direction = it) }
                    )
                }
            }
            if (mode == BookFilterSheetMode.FILTER) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.browse_lock_filter), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.browse_lock_filter_summary),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = locked, onCheckedChange = { locked = it })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    draft = if (mode == BookFilterSheetMode.SORT) {
                        draft.copy(sort = BookSortOption.SERVER_DEFAULT, direction = SortDirection.ASCENDING)
                    } else {
                        draft.copy(
                            title = null,
                            author = null,
                            series = null,
                            genre = null,
                            readStatus = BookReadFilter.ALL,
                            format = BookFormatFilter.ALL,
                            readStatuses = emptySet(),
                            formats = emptySet()
                        )
                    }
                }) { Text(stringResource(R.string.browse_reset)) }
                Button(onClick = { onApply(draft, locked) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.browse_apply)) }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun SeriesFilterSheet(
    initial: SeriesCatalogFilter,
    mode: SeriesFilterSheetMode,
    showLibraryFilter: Boolean,
    initialLocked: Boolean,
    libraries: List<LibrarySummary>,
    onDismiss: () -> Unit,
    onApply: (SeriesCatalogFilter, Boolean) -> Unit
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    var locked by remember(initialLocked) { mutableStateOf(initialLocked) }
    val completionLabels = preferenceChoiceLabels(
        SeriesCompletionFilter.entries.toList(),
        SeriesCompletionFilter::labelRes
    )
    val seriesSortLabels = preferenceChoiceLabels(
        SeriesSortOption.entries.toList(),
        SeriesSortOption::labelRes
    )
    val directionLabels = preferenceChoiceLabels(
        SortDirection.entries.toList(),
        SortDirection::labelRes
    )
    val allLibrariesLabel = stringResource(R.string.browse_all_libraries)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(if (mode == SeriesFilterSheetMode.SORT) R.string.browse_sort_series else R.string.browse_filter_series),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                stringResource(if (mode == SeriesFilterSheetMode.SORT) R.string.browse_sort_series_summary else R.string.browse_filter_series_summary),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (mode == SeriesFilterSheetMode.FILTER) {
            OutlinedTextField(
                value = draft.query.orEmpty(),
                onValueChange = { draft = draft.copy(query = it) },
                label = { Text(stringResource(R.string.browse_title_contains)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.author.orEmpty(),
                onValueChange = { draft = draft.copy(author = it) },
                label = { Text(stringResource(R.string.browse_author_contains)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.genre.orEmpty(),
                onValueChange = { draft = draft.copy(genre = it) },
                label = { Text(stringResource(R.string.browse_genre)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (showLibraryFilter && libraries.isNotEmpty()) {
                val libraryOptions = listOf<String?>(null) + libraries.map { it.id }
                val selectedLibraries: Set<String?> = if (draft.effectiveLibraryIds.isEmpty()) {
                    setOf(null)
                } else {
                    draft.effectiveLibraryIds
                }
                val libraryGroup: @Composable () -> Unit = {
                    Column {
                        Text(stringResource(R.string.browse_library), style = MaterialTheme.typography.titleMedium)
                        CheckboxChoiceColumn(
                            options = libraryOptions,
                            selected = selectedLibraries,
                            label = { id -> libraries.firstOrNull { it.id == id }?.name ?: allLibrariesLabel },
                            onSelected = { option ->
                                val next = toggleExclusiveFilterSelection(selectedLibraries, option, null)
                                val ids = next.filterNotNull().toSet()
                                draft = draft.copy(
                                    libraryId = ids.singleOrNull(),
                                    libraryIds = ids
                                )
                            }
                        )
                    }
                }
                libraryGroup()
            }
            val selectedCompletions = if (draft.effectiveCompletions.any { it == SeriesCompletionFilter.ALL }) {
                setOf(SeriesCompletionFilter.ALL)
            } else {
                draft.effectiveCompletions
            }
            Column {
                Text(stringResource(R.string.browse_completion), style = MaterialTheme.typography.titleMedium)
                CheckboxChoiceColumn(
                    options = SeriesCompletionFilter.entries,
                    selected = selectedCompletions,
                    label = { completionLabels.getValue(it) },
                    onSelected = { option ->
                        val next = toggleExclusiveFilterSelection(
                            selectedCompletions,
                            option,
                            SeriesCompletionFilter.ALL
                        )
                        draft = draft.copy(
                            completion = next.singleOrNull() ?: SeriesCompletionFilter.ALL,
                            completions = next
                        )
                    }
                )
            }
            }
            if (mode == SeriesFilterSheetMode.SORT) {
                Text(stringResource(R.string.browse_sort), style = MaterialTheme.typography.titleMedium)
                SortDropdown(
                    testTag = "browse-series-sort-dropdown",
                    options = SeriesSortOption.entries,
                    selected = draft.sort,
                    label = { seriesSortLabels.getValue(it) },
                    onSelected = { draft = draft.copy(sort = it) }
                )
                SortDropdown(
                    testTag = "browse-series-direction-dropdown",
                    options = SortDirection.entries,
                    selected = draft.direction,
                    label = { directionLabels.getValue(it) },
                    onSelected = { draft = draft.copy(direction = it) }
                )
            }
            if (mode == SeriesFilterSheetMode.FILTER) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.browse_lock_filter), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.browse_lock_filter_summary),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = locked, onCheckedChange = { locked = it })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    draft = if (mode == SeriesFilterSheetMode.SORT) {
                        draft.copy(sort = SeriesSortOption.NAME, direction = SortDirection.ASCENDING)
                    } else {
                        SeriesCatalogFilter(query = draft.query)
                    }
                }) { Text(stringResource(R.string.browse_reset)) }
                Button(onClick = { onApply(draft, locked) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.browse_apply)) }
            }
        }
    }
}

@Composable
private fun <T> FilterChoiceRow(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelected: (T) -> Unit
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelected(option) },
                label = { Text(label(option)) }
            )
        }
    }
}

@Composable
private fun <T> CheckboxChoiceColumn(
    options: List<T>,
    selected: Set<T>,
    label: (T) -> String,
    onSelected: (T) -> Unit
) {
    Column {
        options.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelected(option) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = option in selected, onCheckedChange = { onSelected(option) })
                Text(label(option))
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun <T> SortDropdown(
    testTag: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelected: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().testTag(testTag)
        ) {
            Text(label(selected), modifier = Modifier.weight(1f))
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun AuthorsCatalogScreen(
    query: String,
    modifier: Modifier,
    loader: suspend (String?, Int) -> AuthorCatalogPage,
    imageLoader: suspend (String) -> ByteArray?,
    onAuthorSelected: (AuthorSummary) -> Unit,
    cacheKey: String = "default",
    cacheRevision: Long = 0L
) {
    val normalizedQuery = query.takeIf { it.isNotBlank() }
    val initialCacheKey = AuthorsCatalogUiCacheKey(cacheKey, normalizedQuery, cacheRevision)
    val initialCached = remember(initialCacheKey) { authorsCatalogUiCache.get(initialCacheKey) }
    var items by remember(query, cacheKey, cacheRevision) {
        mutableStateOf(initialCached?.items.orEmpty())
    }
    var total by remember(query, cacheKey, cacheRevision) {
        mutableStateOf(initialCached?.total ?: initialCached?.items?.size ?: 0)
    }
    var isLoading by remember(query, cacheKey, cacheRevision) {
        mutableStateOf(initialCached == null)
    }
    var isRefreshing by remember(query) { mutableStateOf(false) }
    var reloadKey by remember(query) { mutableIntStateOf(0) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val navigationMotionDisabled = LocalNavigationMotionDisabled.current

    LaunchedEffect(query, cacheKey, cacheRevision) {
        if (query.isNotBlank()) delay(300)
        val cacheKeyValue = AuthorsCatalogUiCacheKey(cacheKey, normalizedQuery, cacheRevision)
        val cached = authorsCatalogUiCache.get(cacheKeyValue)
        if (cached != null) {
            items = cached.items
            total = cached.total ?: cached.items.size
            isLoading = false
        } else {
            isLoading = true
            items = emptyList()
            total = 0
        }
        gridState.scrollToItem(0)
        val catalog = try {
            UiCacheForegroundLoads.run {
                withContext(Dispatchers.IO) {
                    loadCompleteAuthorCatalog { page ->
                        loader(normalizedQuery, page)
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
        if (catalog != null) {
            val sorted = withContext(Dispatchers.Default) {
                catalog.items.sortedWith(
                    compareBy<AuthorSummary> { it.name.trim().lowercase() }.thenBy { it.id }
                )
            }
            val normalized = catalog.copy(items = sorted, total = catalog.total ?: sorted.size)
            items = sorted
            total = normalized.total ?: sorted.size
            authorsCatalogUiCache.put(cacheKeyValue, normalized)
        }
        isLoading = false
    }
    LaunchedEffect(reloadKey) {
        if (reloadKey == 0) return@LaunchedEffect
        try {
            val catalog = UiCacheForegroundLoads.run {
                withContext(Dispatchers.IO) {
                    loadCompleteAuthorCatalog { page ->
                        loader(query.takeIf { it.isNotBlank() }, page)
                    }
                }
            }
            if (catalog.items.isNotEmpty() || items.isEmpty()) {
                val sorted = withContext(Dispatchers.Default) {
                    catalog.items.sortedWith(
                        compareBy<AuthorSummary> { it.name.trim().lowercase() }.thenBy { it.id }
                    )
                }
                val normalized = catalog.copy(items = sorted, total = catalog.total ?: sorted.size)
                items = sorted
                total = normalized.total ?: sorted.size
                authorsCatalogUiCache.put(
                    AuthorsCatalogUiCacheKey(cacheKey, normalizedQuery, cacheRevision),
                    normalized
                )
            }
        } finally {
            isRefreshing = false
        }
    }
    val onRefresh: () -> Unit = {
        if (!isRefreshing && !isLoading) {
            isRefreshing = true
            reloadKey += 1
        }
    }
    val jumpTargets = remember(items, isLoading) {
        if (isLoading) emptyList() else buildAuthorJumpTargets(items)
    }

    val hasJumpRail = jumpTargets.isNotEmpty()
    val showUnknownLoading = rememberDelayedSkeletonVisible(
        isLoading = isLoading && items.isEmpty()
    )
    PullToRefreshLayout(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("authors_catalog_pull_to_refresh")
    ) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            if (total > 0) {
                stringResource(R.string.browse_authors_count, total)
            } else {
                stringResource(R.string.browse_browse_every_author)
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("authors_catalog_toolbar")
                .padding(
                    start = CATALOG_GRID_PADDING,
                    top = CATALOG_GRID_PADDING,
                    end = CATALOG_GRID_PADDING
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = LocalLibraryCardSize.current.gridMinSize),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = CATALOG_GRID_PADDING,
                top = CATALOG_GRID_PADDING,
                end = catalogGridEndPadding(hasJumpRail),
                bottom = CATALOG_GRID_PADDING
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        if (showUnknownLoading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                CatalogLoadingPlaceholder(
                    modifier = Modifier.fillMaxWidth().height(140.dp)
                )
            }
        }
        if (items.isEmpty() && !isLoading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.browse_no_authors), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        gridItems(items, key = { "catalog-author-${it.id}" }) { author ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("author_card_${author.id}")
                    .clickable { onAuthorSelected(author) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CatalogImage(
                        url = author.photoUrl,
                        label = stringResource(R.string.browse_cover_photo, author.name),
                        loader = imageLoader,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                    )
                    Text(author.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        stringResource(R.string.browse_books_count, author.bookCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        }
        if (hasJumpRail) {
        LibraryJumpRail(
            targets = jumpTargets,
            direction = SortDirection.ASCENDING,
            activeLabel = activeCatalogJumpLabel(
                gridState.firstVisibleItemIndex,
                jumpTargets,
                items.getOrNull(gridState.firstVisibleItemIndex)?.let { libraryJumpLabel(it.name) }
            ),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp, bottom = 12.dp),
                onJump = { index ->
                    scope.launch {
                        if (navigationMotionDisabled) {
                            gridState.scrollToItem(index)
                        } else {
                            gridState.animateScrollToItem(index)
                        }
                    }
                }
            )
        }
        }
        }
    }
}

@Composable
private fun AuthorDetails(
    author: AuthorSummary,
    modifier: Modifier,
    booksLoader: suspend (String, Int) -> AuthorBooksPage?,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onAuthorResolved: (AuthorSummary) -> Unit = {},
    onBookSelected: (BookSummary) -> Unit,
    downloadState: BrowserState? = null,
    onDownload: ((BookSummary) -> Unit)? = null,
    onCancelDownload: ((BookSummary) -> Unit)? = null,
    onClearFailedDownload: ((BookSummary) -> Unit)? = null,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?
) {
    val page by produceState<AuthorBooksPage?>(initialValue = null, author.id) {
        value = booksLoader(author.id, 0)
    }
    LaunchedEffect(page?.author) {
        page?.author?.let(onAuthorResolved)
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = LocalLibraryCardSize.current.gridMinSize),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OrbitEyebrow(stringResource(R.string.browse_author))
                Text(author.name, style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(
                        R.string.browse_books_count,
                        page?.total ?: author.bookCount
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (page == null) item(span = { GridItemSpan(maxLineSpan) }) { LoadingFeedRow(stringResource(R.string.browse_loading_books)) }
        if (page != null && page!!.items.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.browse_no_books), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        gridItems(page?.items.orEmpty(), key = { "author-book-${it.id}" }) { book ->
            BookPosterCard(
                book = book,
                coverLoader = coverLoader,
                onClick = { onBookSelected(book) },
                downloadState = downloadState.cardDownloadState(book),
                onDownload = onDownload?.let { download -> { download(book) } },
                onCancelDownload = onCancelDownload?.let { cancel -> { cancel(book) } },
                onClearFailedDownload = onClearFailedDownload?.let { clear -> { clear(book) } },
                onDeleteLocalCopy = { onDeleteLocalCopy(book) },
                onMarkAsRead = { onMarkAsRead(book) },
                onMarkAsUnread = { onMarkAsUnread(book) },
                onMarkAsStatus = onMarkAsStatus?.let { mark -> { statusBook, status -> mark(statusBook, status) } },
                useBookAspectRatioForSlot = true
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookAvailableFormatsLabel(
    book: BookSummary,
    modifier: Modifier = Modifier
) {
    val formats = remember(book.availableFormats, book.format, book.mediaKind) {
        bookAvailableFormatsForDisplay(book)
    }
    val downloaded = remember(
        book.downloadedFormats,
        book.localPath,
        book.format,
        book.mediaKind
    ) {
        downloadedFormatLabels(book).toSet()
    }
    AvailableFormatsLabel(formats, "book-format-label-${book.id}", downloaded, modifier)
}

/**
 * An endless marquee redraws every visible card's label each frame, and on an e-ink panel each
 * frame is a refresh. Reduce Motion and the Colour e-ink theme turn it off; otherwise it scrolls
 * as before, so the clipped formats stay readable.
 */
internal fun formatLabelMarqueeIterations(reduceMotion: Boolean, colorEinkTheme: Boolean): Int? =
    if (reduceMotion || colorEinkTheme) null else Int.MAX_VALUE

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.formatLabelMarquee(reduceMotion: Boolean, colorEinkTheme: Boolean): Modifier =
    formatLabelMarqueeIterations(reduceMotion, colorEinkTheme)
        ?.let { iterations -> basicMarquee(iterations = iterations) }
        ?: this

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AvailableFormatsLabel(
    formats: List<String>,
    testTagId: String,
    downloadedFormats: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    if (formats.isEmpty()) return
    val primaryColor = MaterialTheme.colorScheme.primary
    val label = remember(formats, downloadedFormats, primaryColor) {
        buildAnnotatedString {
            formats.forEachIndexed { index, format ->
                if (index > 0) append(" · ")
                if (format in downloadedFormats) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = primaryColor)) {
                        append("✓ ")
                        append(format)
                    }
                } else {
                    append(format)
                }
            }
        }
    }
    val availableFormatsDescription = stringResource(
        R.string.browse_available_formats_cd,
        formats.joinToString(", ")
    )
    val downloadedFormatsDescription = if (downloadedFormats.isNotEmpty()) {
        stringResource(
            R.string.browse_downloaded_locally_cd,
            downloadedFormats.joinToString(", ")
        )
    } else {
        null
    }
    Text(
        text = label,
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = buildString {
                    append(availableFormatsDescription)
                    downloadedFormatsDescription?.let { append(" ").append(it) }
                }
            }
            .testTag(testTagId),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelSmall
    )
}

@Composable
private fun CombinedBookPosterText(
    book: BookSummary,
    displayTitle: String,
    seriesMetadata: String,
    statusText: String?,
    separateSeriesIndex: Boolean = false
) {
    val formats = remember(book.availableFormats, book.format, book.mediaKind) {
        bookAvailableFormatsForDisplay(book)
    }
    val downloaded = remember(
        book.downloadedFormats,
        book.localPath,
        book.format,
        book.mediaKind
    ) {
        downloadedFormatLabels(book).toSet()
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val labelStyle = MaterialTheme.typography.labelSmall
    val formatText = remember(
        formats,
        downloaded,
        primaryColor,
        labelStyle
    ) {
        buildAnnotatedString {
            formats.forEachIndexed { index, format ->
                if (index > 0) append(" · ")
                withStyle(
                    SpanStyle(
                        color = primaryColor,
                        fontSize = labelStyle.fontSize,
                        fontWeight = if (format in downloaded) FontWeight.Bold else labelStyle.fontWeight
                    )
                ) {
                    if (format in downloaded) append("✓ ")
                    append(format)
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        if (formats.isNotEmpty()) {
            Text(
                text = formatText,
                modifier = Modifier
                    .testTag("book-format-label-${book.id}"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Text(
            text = displayTitle,
            modifier = Modifier.fillMaxWidth(),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium
        )
        if (seriesMetadata.isNotBlank()) {
            if (separateSeriesIndex && book.seriesIndex != null && !book.seriesName.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            R.string.browse_series_index_label,
                            formatSeriesIndex(book.seriesIndex)
                        ),
                        modifier = Modifier.padding(end = 4.dp),
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = book.seriesName,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else {
                Text(
                    text = seriesMetadata,
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        statusText?.let { value ->
            Text(
                text = value,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = primaryColor,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

internal fun bookCardSeriesMetadata(
    book: BookSummary,
    showSeriesIndex: Boolean
): String = buildList {
    // Put the index first so ellipsizing a long series name keeps the index visible.
    if (showSeriesIndex || !book.seriesName.isNullOrBlank()) {
        book.seriesIndex?.let { index -> add("#${formatSeriesIndex(index)}") }
    }
    book.seriesName?.takeIf(String::isNotBlank)?.let(::add)
}.joinToString(" · ")

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookPosterCard(
    book: BookSummary,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onClick: () -> Unit,
    showSeriesIndex: Boolean = false,
    enabled: Boolean = true,
    displayTitle: String = book.title,
    supportingText: String? = null,
    downloadState: CardDownloadState = CardDownloadState(),
    onDownload: (() -> Unit)? = null,
    onCancelDownload: (() -> Unit)? = null,
    onClearFailedDownload: (() -> Unit)? = null,
    onMarkAsRead: (() -> Unit)? = null,
    onMarkAsUnread: (() -> Unit)? = null,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)? = null,
    onDeleteLocalCopy: (() -> Unit)? = null,
    cardWidth: androidx.compose.ui.unit.Dp? = null,
    isSelected: Boolean = false,
    onToggleSelection: (() -> Unit)? = null,
    useBookAspectRatioForSlot: Boolean = false
) {
    if (!LocalShowBookCardDetails.current) {
        MinimalBookPosterCard(
            book = book,
            coverLoader = coverLoader,
            displayTitle = displayTitle,
            onClick = onClick,
            enabled = enabled,
            cardWidth = cardWidth,
            useBookAspectRatioForSlot = useBookAspectRatioForSlot
        )
        return
    }
    val isBookCard = supportingText == null && displayTitle == book.title
    val fileId = book.fileId
    val isDownloading = downloadState.isDownloading
    val downloadFailed = downloadState.failed
    val hasDownloadAction = fileId != null && onDownload != null && !book.isServerMissing
    val hasActions = enabled && (onMarkAsStatus != null || onMarkAsRead != null || onMarkAsUnread != null || (book.isDownloaded && onDeleteLocalCopy != null) || hasDownloadAction || isDownloading || downloadFailed)
    var showActions by remember(book.id) { mutableStateOf(false) }
    var showStatusMenu by remember(book.id) { mutableStateOf(false) }
    val selectedStateDescription = if (isSelected) {
        stringResource(R.string.browse_selected)
    } else {
        null
    }
    val status = when {
        book.isLocalOnly -> stringResource(R.string.browse_local_only)
        book.isServerMissing -> stringResource(R.string.browse_missing_on_server)
        downloadState.offline && !book.isDownloaded ->
            stringResource(R.string.browse_unavailable_offline)
        book.isRead && book.isDownloaded -> stringResource(R.string.browse_read_offline)
        book.isRead -> stringResource(R.string.browse_read)
        book.isDownloaded -> stringResource(R.string.browse_offline)
        book.progressPercent?.let { it > 0f } == true ->
            stringResource(R.string.browse_in_progress)
        else -> null
    }
    val statusText = status?.let {
        if (book.offlineSizeBytes != null && book.isDownloaded) {
            stringResource(R.string.browse_offline_with_size, formatByteSize(book.offlineSizeBytes))
        } else {
            it
        }
    }
    val secondaryMetadata = when {
        isBookCard -> bookCardSeriesMetadata(book, showSeriesIndex)
        else -> buildList {
            supportingText?.takeIf(String::isNotBlank)?.let(::add)
            book.author?.takeIf(String::isNotBlank)?.let(::add)
        }.joinToString(" · ")
    }
    val actions: @Composable () -> Unit = {
        if (hasActions) {
            Box {
                IconButton(
                    onClick = { showActions = true },
                    modifier = Modifier.size(BOOK_CARD_OVERFLOW_SIZE)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.browse_more_options_for, book.title)
                    )
                }
                if (showActions) {
                    DropdownMenu(
                        expanded = true,
                        onDismissRequest = { showActions = false }
                    ) {
                        onMarkAsStatus?.let { _ ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_mark_as)) },
                                onClick = {
                                    showActions = false
                                    showStatusMenu = true
                                }
                            )
                        }
                        if (onMarkAsStatus == null) onMarkAsRead?.let { markAsRead ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_mark_as_read)) },
                                onClick = {
                                    showActions = false
                                    markAsRead()
                                }
                            )
                        }
                        if (onMarkAsStatus == null) onMarkAsUnread?.let { markAsUnread ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_mark_as_unread)) },
                                onClick = {
                                    showActions = false
                                    markAsUnread()
                                }
                            )
                        }
                        if (isDownloading) {
                            onCancelDownload?.let { cancel ->
                                DropdownMenuItem(text = { Text(stringResource(R.string.common_cancel)) }, onClick = { showActions = false; cancel() })
                            }
                        } else if (downloadFailed) {
                            if (!book.isServerMissing) onDownload?.let { retry ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (book.isDownloaded) {
                                                stringResource(R.string.browse_update_local)
                                            } else {
                                                stringResource(R.string.common_retry)
                                            }
                                        )
                                    },
                                    onClick = { showActions = false; retry() }
                                )
                            }
                            onClearFailedDownload?.let { clear ->
                                DropdownMenuItem(text = { Text(stringResource(R.string.browse_clear)) }, onClick = { showActions = false; clear() })
                            }
                        } else if (!book.isDownloaded && !book.isServerMissing && !downloadState.offline) {
                            onDownload?.let { download ->
                                DropdownMenuItem(text = { Text(stringResource(R.string.browse_download_local)) }, onClick = { showActions = false; download() })
                            }
                        }
                        if (book.isDownloaded) onDeleteLocalCopy?.let { deleteLocal -> DropdownMenuItem(text = { Text(stringResource(R.string.browse_delete_local)) }, onClick = { showActions = false; deleteLocal() }) }
                    }
                }
                if (showStatusMenu) onMarkAsStatus?.let { markAsStatus ->
                    BookDetailReadingStatusMenu(
                        expanded = true,
                        currentStatus = book.readStatus,
                        onDismissRequest = { showStatusMenu = false },
                        onStatusSelected = { status ->
                            showStatusMenu = false
                            markAsStatus(book, status)
                        }
                    )
                }
            }
        }
    }
    // Selection is a visual treatment only. It must not add padding or change the card's measured
    // size, and the final outline should sit above cover overlays such as the unread marker.
    Box(
        modifier = Modifier
            .then(cardWidth?.let { Modifier.width(it) } ?: Modifier.fillMaxWidth())
            .then(if (isSelected) Modifier.background(MaterialTheme.colorScheme.primaryContainer, CardDefaults.shape) else Modifier)
            .testTag("book_card_${book.id}")
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = if (onToggleSelection != null) onToggleSelection else if (hasActions) ({ showActions = true }) else null
            )
            .semantics {
                contentDescription = buildString {
                    append(displayTitle)
                    supportingText?.let { append(", $it") }
                    status?.let { append(", $it") }
                }
                if (!enabled) disabled()
                selectedStateDescription?.let { stateDescription = it }
            }
    ) {
        Box(modifier = Modifier.clip(CardDefaults.shape)) {
            Column(
                modifier = Modifier.padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box {
                    BookCardCoverSlot(
                        book,
                        coverLoader,
                        targetWidth = cardWidth,
                        useBookAspectRatioForSlot = useBookAspectRatioForSlot
                    )
                    Box(Modifier.align(Alignment.BottomEnd)) { actions() }
                }
                CombinedBookPosterText(
                    book = book,
                    displayTitle = displayTitle,
                    seriesMetadata = secondaryMetadata,
                    statusText = statusText,
                    separateSeriesIndex = isBookCard
                )
            }
        }
        if (isSelected) {
            val selectionColor = MaterialTheme.colorScheme.primary
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawWithContent {
                        drawContent()
                        drawRoundRect(
                            color = selectionColor,
                            style = Stroke(width = 2.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                                12.dp.toPx(),
                                12.dp.toPx()
                            )
                        )
                    }
            )
        }
    }
}

@Composable
private fun MinimalBookPosterCard(
    book: BookSummary,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    displayTitle: String,
    onClick: () -> Unit,
    enabled: Boolean,
    cardWidth: androidx.compose.ui.unit.Dp?,
    useBookAspectRatioForSlot: Boolean
) {
    Column(
        modifier = Modifier
            .then(cardWidth?.let { Modifier.width(it) } ?: Modifier.fillMaxWidth())
            .testTag("book_card_${book.id}")
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = displayTitle },
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        BookCardCoverSlot(
            book,
            coverLoader,
            targetWidth = cardWidth,
            useBookAspectRatioForSlot = useBookAspectRatioForSlot
        )
        Text(
            displayTitle,
            modifier = Modifier.fillMaxWidth(),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
private fun <T> preferenceChoiceLabels(
    values: List<T>,
    labelRes: (T) -> Int
): Map<T, String> {
    val labels = LinkedHashMap<T, String>(values.size)
    for (value in values) {
        labels[value] = stringResource(labelRes(value))
    }
    return labels
}

@Composable
internal fun OptionsScreen(
    preferences: AppPreferences,
    libraries: List<LibrarySummary> = emptyList(),
    serverUrl: String = "",
    profileId: String? = null,
    homeShelfPreferences: HomeShelfPreferences = HomeShelfPreferences(),
    onPreferencesChange: (AppPreferences) -> Unit,
    storageUsageLoader: suspend () -> StorageUsage = { StorageUsage() },
    onClearCache: suspend () -> Unit = {},
    offlineCacheAvailable: Boolean = true,
    offlineCacheStatusLoader: suspend () -> OfflineCacheStatus = { OfflineCacheStatus() },
    onStartOfflineCacheUpdate: suspend () -> Boolean = { false },
    onCancelOfflineCacheUpdate: suspend () -> Unit = {},
    onClearOfflineCache: suspend () -> Unit = {},
    controlledSelectedCategory: OptionsCategory? = null,
    controlledSubDestination: String? = null,
    onSelectedCategoryChange: ((OptionsCategory?) -> Unit)? = null,
    onSubDestinationChange: ((String?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var openDialog by rememberSaveable { mutableStateOf<OptionsDialog?>(null) }
    var localSelectedCategory by rememberSaveable { mutableStateOf<OptionsCategory?>(null) }
    var localSubDestination by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCategory = if (onSelectedCategoryChange == null) {
        localSelectedCategory
    } else {
        controlledSelectedCategory
    }
    val subDestination = if (onSubDestinationChange == null) {
        localSubDestination
    } else {
        controlledSubDestination
    }
    val updateSelectedCategory: (OptionsCategory?) -> Unit = { next ->
        if (onSelectedCategoryChange == null) {
            localSelectedCategory = next
        } else {
            onSelectedCategoryChange(next)
        }
    }
    val updateSubDestination: (String?) -> Unit = { next ->
        if (onSubDestinationChange == null) {
            localSubDestination = next
        } else {
            onSubDestinationChange(next)
        }
    }
    BackHandler(
        enabled = onSelectedCategoryChange == null && selectedCategory != null
    ) { updateSelectedCategory(null) }
    BackHandler(
        enabled = onSubDestinationChange == null && subDestination != null
    ) { updateSubDestination(null) }
    var readingLibraryId by rememberSaveable {
        mutableStateOf(libraries.firstOrNull()?.id)
    }
    LaunchedEffect(libraries) {
        if (readingLibraryId !in libraries.map { it.id }) {
            readingLibraryId = libraries.firstOrNull()?.id
        }
    }
    var storageRefreshKey by rememberSaveable { mutableStateOf(0) }
    var isClearingCache by remember { mutableStateOf(false) }
    var storageMessage by remember { mutableStateOf<String?>(null) }
    var offlineCacheRefreshKey by rememberSaveable { mutableIntStateOf(0) }
    var automaticDownloadRefreshKey by rememberSaveable { mutableIntStateOf(0) }
    var showClearDownloadedBooks by remember { mutableStateOf(false) }
    var isClearingDownloadedBooks by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var permissionRefreshKey by rememberSaveable { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionRefreshKey += 1
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionSpecs = remember(permissionRefreshKey) { appPermissionSpecs() }
    var languageTag by remember { mutableStateOf(AppLocale.readTag(context)) }
    val languageLabels = AppLocale.languages.associate { language ->
        language.tag to stringResource(language.labelRes)
    }
    val themeLabels = preferenceChoiceLabels(
        AppThemeMode.values().toList(),
        AppThemeMode::displayNameRes
    )
    val openingScreenLabels = preferenceChoiceLabels(
        DefaultOpeningScreen.values().toList(),
        DefaultOpeningScreen::displayNameRes
    )
    val tabletModeLabels = preferenceChoiceLabels(
        TabletLayoutMode.values().toList(),
        TabletLayoutMode::displayNameRes
    )
    val tabletLayoutState = TabletLayout.state
    val libraryCardSizeLabels = preferenceChoiceLabels(
        LibraryCardSize.values().toList(),
        LibraryCardSize::displayNameRes
    )
    val cellularDownloadLabels = preferenceChoiceLabels(
        CellularDownloadPolicy.values().toList(),
        CellularDownloadPolicy::displayNameRes
    )
    val backgroundRefreshLabels = preferenceChoiceLabels(
        BackgroundRefreshNetworkPolicy.values().toList(),
        BackgroundRefreshNetworkPolicy::displayNameRes
    )
    val downloadStorageSelectionStore = remember(context) {
        DownloadStorageSelectionStore(context)
    }
    var downloadStorageSelection by remember {
        mutableStateOf(downloadStorageSelectionStore.read())
    }
    var downloadStorageMessage by remember { mutableStateOf<String?>(null) }
    val downloadFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { downloadStorageSelectionStore.select(uri) }
                }
                result.onSuccess { selection ->
                    downloadStorageSelection = selection
                    downloadStorageMessage = context.getString(
                        R.string.settings_download_location_new_downloads,
                        selection.displayName
                            ?: context.getString(R.string.settings_download_location_selected_folder)
                    )
                    storageRefreshKey += 1
                }.onFailure { error ->
                    downloadStorageMessage = error.message
                        ?: context.getString(R.string.settings_download_location_select_failed)
                }
            }
        }
    }
    val automaticProfileId = profileId ?: serverProfileId(serverUrl)
    val automaticStorageScopeId =
        downloadStorageScopeId(context, serverUrl, automaticProfileId) ?: "unresolved-account"
    val automaticOwner = AutomaticDownloadOwnerKey(
        profileId = automaticProfileId,
        serverUrl = serverUrl,
        storageScopeId = automaticStorageScopeId
    )
    val automaticPolicyStore = remember { AutomaticDownloadPolicyStore(context) }
    var automaticPolicy by remember(automaticProfileId, serverUrl, automaticStorageScopeId) {
        mutableStateOf(
            automaticPolicyStore.read(
                automaticProfileId,
                serverUrl,
                automaticStorageScopeId
            )
        )
    }
    val automaticStatus by produceState(
        initialValue = AutomaticDownloadStatusStore(context).read(
            automaticProfileId,
            automaticStorageScopeId
        ),
        automaticDownloadRefreshKey,
        automaticProfileId,
        automaticStorageScopeId
    ) {
        repeat(160) { attempt ->
            value = AutomaticDownloadStatusStore(context).read(
                automaticProfileId,
                automaticStorageScopeId
            )
            if (attempt > 1 && value.state != AutomaticDownloadRunState.RUNNING) return@produceState
            delay(750)
        }
    }
    val saveAutomaticPolicy: (AutomaticDownloadPolicy) -> Unit = { requested ->
        val requestedOwner = requested.ownerKey()
        val liveOwner = currentAutomaticDownloadOwnerKey(
            context = context,
            expectedProfileId = requested.profileId,
            serverUrl = requested.serverUrl
        )
        if (automaticDownloadOwnersMatch(requestedOwner, automaticOwner) &&
            liveOwner != null &&
            automaticDownloadOwnersMatch(requestedOwner, liveOwner)
        ) {
            val saved = automaticPolicyStore.save(requested)
            automaticPolicy = saved
            AutomaticDownloadScheduler.reconfigure(context, saved)
            automaticDownloadRefreshKey += 1
        } else {
            storageMessage = context.getString(R.string.settings_profile_changed)
        }
    }
    val storageUsage by produceState<StorageUsage?>(initialValue = null, storageRefreshKey) {
        value = runCatching { storageUsageLoader() }.getOrNull()
    }
    val portableStorageStatus by produceState<Pair<PortableStorageAvailability, Long?>?>(
        initialValue = null,
        downloadStorageSelection,
        storageRefreshKey
    ) {
        value = withContext(Dispatchers.IO) {
            downloadStorageSelectionStore.availability(downloadStorageSelection) to
                downloadStorageSelectionStore.availableBytes(downloadStorageSelection)
        }
    }
    val offlineCacheStatus by produceState(
        initialValue = OfflineCacheStatus(),
        offlineCacheRefreshKey,
        offlineCacheAvailable
    ) {
        if (!offlineCacheAvailable) {
            value = OfflineCacheStatus()
            return@produceState
        }
        do {
            value = runCatching { offlineCacheStatusLoader() }.getOrDefault(value)
            if (value.state == OfflineCacheRunState.RUNNING) delay(750) else break
        } while (true)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("options-list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (selectedCategory == null) {
            item(key = "options-categories") {
                SettingsGroup(modifier = Modifier.testTag("options-categories")) {
                    OptionsCategory.values().forEach { category ->
                        val icon = when (category) {
                            OptionsCategory.APPEARANCE -> Icons.Default.Star
                            OptionsCategory.GENERAL -> Icons.Default.Settings
                            OptionsCategory.PLAYBACK -> Icons.Default.PlayArrow
                            OptionsCategory.LIBRARY -> Icons.Default.LocalLibrary
                            OptionsCategory.READER -> Icons.AutoMirrored.Filled.MenuBook
                            OptionsCategory.DOWNLOADS_OFFLINE -> Icons.Default.Download
                            OptionsCategory.NETWORK_SYNC -> Icons.Default.SwapHoriz
                            OptionsCategory.PERMISSIONS -> Icons.Default.CheckCircle
                        }
                        SettingsNavigationRow(
                            title = stringResource(category.titleRes),
                            description = stringResource(category.summaryRes),
                            icon = icon,
                            onClick = { updateSelectedCategory(category) },
                            modifier = Modifier.testTag(
                                "options-category-${category.name.lowercase()}"
                            )
                        )
                    }
                }
            }
        }
        if (selectedCategory == OptionsCategory.GENERAL) item(key = "general-settings") {
            SettingsGroup {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_lock_orientation),
                    description = stringResource(R.string.settings_lock_orientation_summary),
                    checked = preferences.lockOrientation,
                    modifier = Modifier.testTag("options-lock-orientation"),
                    onCheckedChange = {
                        onPreferencesChange(preferences.copy(lockOrientation = it))
                    }
                )
                val tabletModeSummary = stringResource(R.string.settings_tablet_mode_summary) + " " +
                    stringResource(
                        if (tabletLayoutState.enabled) {
                            R.string.settings_tablet_mode_active
                        } else {
                            R.string.settings_tablet_mode_inactive
                        }
                    )
                SettingsSelectionRow(
                    title = stringResource(R.string.settings_tablet_mode),
                    value = tabletModeLabels.getValue(preferences.tabletLayoutMode),
                    summary = tabletModeSummary,
                    modifier = Modifier.testTag("options-tablet-mode"),
                    onClick = { openDialog = OptionsDialog.TABLET_MODE }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_immersive_hide_nav),
                    description = stringResource(R.string.settings_immersive_hide_nav_summary),
                    checked = preferences.hideNavigationBarWhileReading,
                    modifier = Modifier.testTag("options-hide-navigation-bar-reading"),
                    onCheckedChange = {
                        onPreferencesChange(preferences.copy(hideNavigationBarWhileReading = it))
                    }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_immersive_hide_status),
                    description = stringResource(R.string.settings_immersive_hide_status_summary),
                    checked = preferences.hideStatusBarWhileReading,
                    modifier = Modifier.testTag("options-hide-status-bar-reading"),
                    onCheckedChange = {
                        onPreferencesChange(preferences.copy(hideStatusBarWhileReading = it))
                    }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_allow_publisher_scripts),
                    description = stringResource(R.string.settings_allow_publisher_scripts_summary),
                    checked = preferences.allowPublisherScripts,
                    modifier = Modifier.testTag("options-allow-publisher-scripts"),
                    onCheckedChange = {
                        onPreferencesChange(preferences.copy(allowPublisherScripts = it))
                    }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_show_publisher_script_notice),
                    description = stringResource(R.string.settings_show_publisher_script_notice_summary),
                    checked = preferences.showPublisherScriptBlockedNotice,
                    modifier = Modifier.testTag("options-show-publisher-script-notice"),
                    onCheckedChange = {
                        onPreferencesChange(preferences.copy(showPublisherScriptBlockedNotice = it))
                    }
                )
                SettingsSelectionRow(
                    title = stringResource(R.string.settings_language),
                    value = languageLabels[languageTag] ?: languageTag,
                    summary = stringResource(R.string.settings_language_summary),
                    modifier = Modifier.testTag("options-language"),
                    onClick = { openDialog = OptionsDialog.LANGUAGE }
                )
                SettingsSelectionRow(
                    title = stringResource(R.string.settings_opening_screen),
                    value = openingScreenLabels.getValue(preferences.defaultOpeningScreen),
                    summary = stringResource(R.string.settings_opening_screen_summary),
                    modifier = Modifier.testTag("options-opening-screen"),
                    onClick = { openDialog = OptionsDialog.OPENING_SCREEN }
                )
                if (homeShelfPreferences.source == HomeShelfPreferenceSource.LOCAL_FALLBACK) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_show_on_deck),
                        description = stringResource(R.string.settings_show_on_deck_summary),
                        checked = preferences.showOnDeckWhenShelfSyncDisabled,
                        modifier = Modifier.testTag("options-show-local-on-deck"),
                        onCheckedChange = {
                            onPreferencesChange(
                                preferences.copy(showOnDeckWhenShelfSyncDisabled = it)
                            )
                        }
                    )
                }
            }
        }
        if (selectedCategory == OptionsCategory.APPEARANCE) item(key = "appearance-settings") {
            SettingsGroup {
                SettingsSelectionRow(
                    title = stringResource(R.string.settings_theme),
                    value = themeLabels.getValue(preferences.themeMode),
                    modifier = Modifier.testTag("options-theme"),
                    onClick = { openDialog = OptionsDialog.THEME }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_reduce_motion),
                    description = stringResource(R.string.settings_reduce_motion_summary),
                    checked = preferences.reduceMotion,
                    modifier = Modifier.testTag("options-reduce-motion"),
                    onCheckedChange = {
                        onPreferencesChange(preferences.copy(reduceMotion = it))
                    }
                )
            }
        }
        if (selectedCategory == OptionsCategory.PLAYBACK && subDestination == null) {
            item(key = "playback-settings") {
                SettingsGroup {
                    SettingsSwitchRow(
                        title = stringResource(R.string.auto_settings_scale_progress_title),
                        description = stringResource(R.string.auto_settings_scale_progress_summary),
                        checked = preferences.scaleProgressByPlaybackSpeed,
                        modifier = Modifier.testTag("options-scale-progress-speed"),
                        onCheckedChange = {
                            onPreferencesChange(preferences.copy(scaleProgressByPlaybackSpeed = it))
                        }
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.auto_settings_timeline_by_chapter_title),
                        description = stringResource(R.string.auto_settings_timeline_by_chapter_summary),
                        checked = preferences.androidAutoTimelineByChapter,
                        modifier = Modifier.testTag("options-aa-timeline-by-chapter"),
                        onCheckedChange = {
                            onPreferencesChange(preferences.copy(androidAutoTimelineByChapter = it))
                        }
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_open_full_audiobook_player),
                        description = stringResource(R.string.settings_open_full_audiobook_player_summary),
                        checked = preferences.openFullAudioPlayerOnStart,
                        modifier = Modifier.testTag("options-full-audiobook-player-on-start"),
                        onCheckedChange = {
                            onPreferencesChange(preferences.copy(openFullAudioPlayerOnStart = it))
                        }
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_confirm_audiobook_seek),
                        description = stringResource(R.string.settings_confirm_audiobook_seek_summary),
                        checked = preferences.confirmAudiobookSeek,
                        modifier = Modifier.testTag("options-confirm-audiobook-seek"),
                        onCheckedChange = {
                            onPreferencesChange(preferences.copy(confirmAudiobookSeek = it))
                        }
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_pause_audiobook),
                        description = stringResource(R.string.settings_pause_audiobook_summary),
                        checked = preferences.pauseAudiobookForAudioInterruptions,
                        modifier = Modifier.testTag("options-pause-audiobook-interruptions"),
                        onCheckedChange = {
                            onPreferencesChange(
                                preferences.copy(pauseAudiobookForAudioInterruptions = it)
                            )
                        }
                    )
                    SettingsNavigationRow(
                        title = stringResource(R.string.auto_settings_dashboard_title),
                        description = stringResource(R.string.auto_settings_dashboard_summary),
                        onClick = { updateSubDestination("android_auto") },
                        modifier = Modifier.testTag("options-playback-android-auto")
                    )
                }
            }
        }
        if (subDestination == "android_auto") {
            item(key = "android-auto-settings") {
                SettingsGroup(
                    modifier = Modifier.testTag("aa-skip-behavior-header"),
                    title = stringResource(R.string.auto_settings_controls_eyebrow)
                ) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.auto_settings_vehicle_skip_title),
                        description = stringResource(R.string.auto_settings_vehicle_skip_summary),
                        checked = preferences.vehicleSkipButtonsJumpChapters,
                        modifier = Modifier.testTag("options-aa-vehicle-skip-chapters"),
                        onCheckedChange = {
                            onPreferencesChange(
                                preferences.copy(vehicleSkipButtonsJumpChapters = it)
                            )
                        }
                    )
                }
            }
        }
        if (selectedCategory == OptionsCategory.LIBRARY) {
            item(key = "library-settings") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SettingsGroup {
                        val cardSizeSummary = when (preferences.libraryCardSize) {
                            LibraryCardSize.AUTO ->
                                stringResource(R.string.settings_library_card_size_auto_summary)
                            LibraryCardSize.SMALL ->
                                stringResource(R.string.settings_library_card_size_small_warning)
                            else -> stringResource(R.string.settings_library_card_size_summary)
                        }
                        SettingsSelectionRow(
                            title = stringResource(R.string.settings_library_card_size),
                            value = libraryCardSizeLabels.getValue(preferences.libraryCardSize),
                            summary = cardSizeSummary,
                            modifier = Modifier.testTag("options-library-card-size"),
                            onClick = { openDialog = OptionsDialog.LIBRARY_CARD_SIZE }
                        )
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_show_detailed_book_cards),
                            description = stringResource(
                                R.string.settings_show_detailed_book_cards_summary
                            ),
                            checked = preferences.showDetailedBookCards,
                            modifier = Modifier.testTag("options-show-detailed-book-cards"),
                            onCheckedChange = {
                                onPreferencesChange(preferences.copy(showDetailedBookCards = it))
                            }
                        )
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_paginated_home_feeds),
                            description = stringResource(
                                R.string.settings_paginated_home_feeds_summary
                            ),
                            checked = preferences.paginatedHomeFeeds,
                            modifier = Modifier.testTag("options-paginated-home-feeds"),
                            onCheckedChange = {
                                onPreferencesChange(preferences.copy(paginatedHomeFeeds = it))
                            }
                        )
                        SettingsPanel(
                            modifier = Modifier.testTag("options-epub-image-minimum-size"),
                            title = stringResource(R.string.settings_epub_image_min_size)
                        ) {
                            Text(
                                stringResource(
                                    R.string.settings_epub_image_min_size_summary,
                                    preferences.epubImageMinimumDimensionPx
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                            val imageMinimumSizeDescription =
                                stringResource(
                                    R.string.settings_epub_image_min_size_content_description
                                )
                            Slider(
                                value = preferences.epubImageMinimumDimensionPx.toFloat(),
                                onValueChange = { next ->
                                    onPreferencesChange(
                                        preferences.copy(
                                            epubImageMinimumDimensionPx =
                                                normalizeEpubImageMinimumDimensionPx(
                                                    next.roundToInt()
                                                )
                                        )
                                    )
                                },
                                valueRange = EPUB_IMAGE_MINIMUM_DIMENSION_MIN_PX.toFloat()..
                                    EPUB_IMAGE_MINIMUM_DIMENSION_MAX_PX.toFloat(),
                                steps = (EPUB_IMAGE_MINIMUM_DIMENSION_MAX_PX -
                                    EPUB_IMAGE_MINIMUM_DIMENSION_MIN_PX) /
                                    EPUB_IMAGE_MINIMUM_DIMENSION_STEP_PX - 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics {
                                        contentDescription = imageMinimumSizeDescription
                                    }
                            )
                        }
                    }
                }
            }
        }
        if (selectedCategory == OptionsCategory.READER) {
            item(key = "reader-settings") {
                val readerPreferenceOwner = remember(profileId) {
                    resolveReaderPreferenceOwnerForProfile(context, profileId)
                }
                ReaderSettingsConfiguration(
                    libraries = libraries,
                    selectedLibraryId = readingLibraryId,
                    preferences = readingLibraryId?.let { libraryId ->
                        readerPreferenceOwner?.let { owner ->
                            preferences.readerPreferencesFor(
                                owner,
                                libraryId,
                                tabletLayoutEnabled = TabletLayout.state.enabled
                            )
                        }
                    },
                    onLibrarySelected = { readingLibraryId = it },
                    onPreferencesChange = { libraryId, readerPreferences ->
                        readerPreferenceOwner?.let { owner ->
                            onPreferencesChange(
                                preferences.withReaderPreferences(
                                    owner,
                                    libraryId,
                                    readerPreferences
                                )
                            )
                        }
                    }
                )
            }
        }
        if (selectedCategory == OptionsCategory.DOWNLOADS_OFFLINE) {
            item(key = "downloads-preferences") {
                SettingsGroup(
                    modifier = Modifier.testTag("data-heading"),
                    title = stringResource(R.string.settings_data_eyebrow)
                ) {
                    SettingsSelectionRow(
                        title = stringResource(R.string.settings_cellular_downloads),
                        value = cellularDownloadLabels.getValue(preferences.cellularDownloadPolicy),
                        summary = stringResource(R.string.settings_cellular_downloads_summary),
                        modifier = Modifier.testTag("options-cellular-downloads"),
                        onClick = { openDialog = OptionsDialog.CELLULAR_DOWNLOADS }
                    )
                    val availability = portableStorageStatus?.first
                        ?: PortableStorageAvailability.TEMPORARILY_UNAVAILABLE
                    val availableBytes = portableStorageStatus?.second
                    SettingsRowSurface(modifier = Modifier.testTag("options-download-location")) {
                        ListItem(
                            headlineContent = {
                                Text(stringResource(R.string.settings_download_location_title))
                            },
                            supportingContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        if (downloadStorageSelection.usesPortableFolder) {
                                            downloadStorageSelection.displayName
                                                ?: stringResource(
                                                    R.string.settings_download_location_selected_folder
                                                )
                                        } else {
                                            stringResource(R.string.settings_download_location_internal)
                                        },
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (downloadStorageSelection.usesPortableFolder) {
                                        Text(
                                            when (availability) {
                                                PortableStorageAvailability.AVAILABLE ->
                                                    availableBytes?.let {
                                                        stringResource(
                                                            R.string.settings_download_location_available,
                                                            formatByteSize(it)
                                                        )
                                                    } ?: stringResource(
                                                        R.string.settings_download_location_available_unknown
                                                    )
                                                PortableStorageAvailability.PERMISSION_REVOKED ->
                                                    stringResource(
                                                        R.string.settings_download_location_permission_revoked
                                                    )
                                                PortableStorageAvailability.TEMPORARILY_UNAVAILABLE ->
                                                    stringResource(
                                                        R.string.settings_download_location_unavailable
                                                    )
                                                PortableStorageAvailability.NOT_CONFIGURED ->
                                                    stringResource(
                                                        R.string.settings_download_location_internal
                                                    )
                                            },
                                            color = if (
                                                availability ==
                                                PortableStorageAvailability.AVAILABLE
                                            ) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Text(
                                        stringResource(R.string.settings_download_location_existing_stay),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (downloadStorageSelection.usesPortableFolder) {
                                        Text(
                                            stringResource(R.string.settings_download_location_managed_subfolder),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    downloadStorageMessage?.let { message ->
                                        Text(
                                            message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            },
                            trailingContent = {
                                Column(horizontalAlignment = Alignment.End) {
                                    TextButton(
                                        onClick = {
                                            downloadStorageMessage = null
                                            downloadFolderLauncher.launch(
                                                downloadStorageSelection.treeUri?.let(Uri::parse)
                                            )
                                        },
                                        modifier = Modifier.testTag("options-choose-download-folder")
                                    ) {
                                        Text(
                                            stringResource(
                                                R.string.settings_download_location_choose_folder
                                            )
                                        )
                                    }
                                    if (downloadStorageSelection.usesPortableFolder) {
                                        TextButton(
                                            onClick = {
                                                downloadStorageSelection =
                                                    downloadStorageSelectionStore.useInternalStorage()
                                                downloadStorageMessage = context.getString(
                                                    R.string.settings_download_location_new_downloads_internal
                                                )
                                                storageRefreshKey += 1
                                            },
                                            modifier = Modifier.testTag(
                                                "options-use-internal-download-storage"
                                            )
                                        ) {
                                            Text(
                                                stringResource(
                                                    R.string.settings_download_location_use_internal
                                                )
                                            )
                                        }
                                    }
                                }
                            },
                            colors = ListItemDefaults.colors(
                                containerColor = Color.Transparent
                            )
                        )
                    }
                    SettingsRowSurface(modifier = Modifier.testTag("options-storage")) {
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.settings_storage)) },
                            supportingContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    val usage = storageUsage
                                    val usageLine = if (usage != null) {
                                        stringResource(
                                            R.string.settings_storage_usage,
                                            formatByteSize(usage.downloadedBytes),
                                            formatByteSize(usage.cacheBytes)
                                        )
                                    } else {
                                        stringResource(R.string.settings_storage_calculating)
                                    }
                                    Text(usageLine)
                                    storageMessage?.let {
                                        Text(
                                            it,
                                            color = MaterialTheme.colorScheme.primary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Text(
                                        stringResource(R.string.settings_storage_clear_hint),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            },
                            trailingContent = {
                                TextButton(
                                    onClick = { openDialog = OptionsDialog.CLEAR_CACHE },
                                    enabled = !isClearingCache,
                                    modifier = Modifier.testTag("options-clear-cache")
                                ) {
                                    Text(
                                        stringResource(
                                            if (isClearingCache) {
                                                R.string.settings_clearing
                                            } else {
                                                R.string.settings_clear_cache
                                            }
                                        )
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(
                                containerColor = Color.Transparent
                            )
                        )
                    }
                }
            }
            if (offlineCacheAvailable) {
                    item(key = "offline-library-cache") {
                        OfflineLibraryCacheConfiguration(
                            preferences = preferences,
                            libraries = libraries,
                            status = offlineCacheStatus,
                            onPreferencesChange = onPreferencesChange,
                            onStart = {
                                scope.launch {
                                    if (!onStartOfflineCacheUpdate()) {
                                        storageMessage = context.getString(
                                            R.string.settings_offline_cache_scope_required
                                        )
                                    }
                                    offlineCacheRefreshKey += 1
                                }
                            },
                            onCancel = {
                                scope.launch {
                                    onCancelOfflineCacheUpdate()
                                    offlineCacheRefreshKey += 1
                                }
                            },
                            onClear = {
                                scope.launch {
                                    onClearOfflineCache()
                                    storageRefreshKey += 1
                                    offlineCacheRefreshKey += 1
                                }
                            }
                        )
                    }
                } else {
                    item(key = "offline-library-cache-unavailable") {
                        SettingsGroup {
                            SettingsRowSurface(
                                modifier = Modifier.testTag("options-offline-cache-unavailable")
                            ) {
                                ListItem(
                                    headlineContent = {
                                        Text(stringResource(R.string.settings_offline_cache_title))
                                    },
                                    supportingContent = {
                                        Text(
                                            stringResource(
                                                R.string.settings_offline_cache_unavailable
                                            )
                                        )
                                    },
                                    colors = ListItemDefaults.colors(
                                        containerColor = Color.Transparent
                                    )
                                )
                            }
                        }
                    }
            }
            item(key = "automatic-book-downloads") {
                AutomaticBookDownloadConfiguration(
                    policy = automaticPolicy,
                    libraries = libraries,
                    downloadLocationName = if (downloadStorageSelection.usesPortableFolder) {
                        downloadStorageSelection.displayName ?: stringResource(
                            R.string.settings_download_location_selected_folder
                        )
                    } else {
                        stringResource(R.string.settings_download_location_internal)
                    },
                    status = automaticStatus,
                    onPolicyChange = saveAutomaticPolicy,
                    ownerIsCurrent = { candidateOwner ->
                        automaticDownloadOwnersMatch(candidateOwner, automaticOwner) &&
                            currentAutomaticDownloadOwnerKey(
                                context = context,
                                expectedProfileId = candidateOwner.profileId,
                                serverUrl = candidateOwner.serverUrl
                            )?.let { liveOwner ->
                                automaticDownloadOwnersMatch(candidateOwner, liveOwner)
                            } == true
                    },
                    onSyncNow = {
                        if (AutomaticDownloadScheduler.enqueueNow(context, automaticPolicy)) {
                            automaticDownloadRefreshKey += 1
                        }
                    },
                    onCancel = {
                        automaticPolicy = AutomaticDownloadScheduler.cancel(
                            context,
                            automaticPolicy
                        )
                        automaticDownloadRefreshKey += 1
                    }
                )
            }
            item(key = "downloaded-books-actions") {
                SettingsGroup {
                    SettingsRowSurface {
                        ListItem(
                            headlineContent = {
                                Text(stringResource(R.string.settings_remove_downloaded_books))
                            },
                            supportingContent = {
                                Text(
                                    stringResource(R.string.settings_remove_downloaded_books_summary)
                                )
                            },
                            trailingContent = {
                                TextButton(
                                    onClick = { showClearDownloadedBooks = true },
                                    enabled = !isClearingDownloadedBooks,
                                    modifier = Modifier.testTag("options-clear-downloaded-books")
                                ) {
                                    Text(
                                        stringResource(
                                            if (isClearingDownloadedBooks) {
                                                R.string.settings_removing
                                            } else {
                                                R.string.settings_remove
                                            }
                                        )
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(
                                containerColor = Color.Transparent
                            )
                        )
                    }
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_confirm_local_delete),
                        description = stringResource(
                            R.string.settings_confirm_local_delete_summary
                        ),
                        checked = preferences.confirmDeleteLocalCopy,
                        modifier = Modifier.testTag("options-confirm-local-delete"),
                        onCheckedChange = {
                            onPreferencesChange(preferences.copy(confirmDeleteLocalCopy = it))
                        }
                    )
                }
            }
        }

        if (selectedCategory == OptionsCategory.NETWORK_SYNC) item(key = "network-sync-settings") {
            SettingsGroup {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_server_loss_friendly_mode),
                    description = stringResource(R.string.settings_server_loss_friendly_mode_summary),
                    checked = preferences.serverLossFriendlyMode,
                    modifier = Modifier.testTag("options-server-loss-friendly-mode"),
                    onCheckedChange = {
                        onPreferencesChange(preferences.copy(serverLossFriendlyMode = it))
                    }
                )
                SettingsSelectionRow(
                    title = stringResource(R.string.settings_background_refresh),
                    value = backgroundRefreshLabels.getValue(
                        preferences.backgroundRefreshNetworkPolicy
                    ),
                    summary = stringResource(R.string.settings_background_refresh_summary),
                    modifier = Modifier.testTag("options-background-refresh"),
                    onClick = { openDialog = OptionsDialog.BACKGROUND_REFRESH }
                )
            }
        }

        if (selectedCategory == OptionsCategory.PERMISSIONS) item(key = "permissions-settings") {
            SettingsGroup(
                modifier = Modifier.testTag("permissions-heading"),
                title = stringResource(R.string.settings_category_permissions)
            ) {
                if (permissionSpecs.isEmpty()) {
                    SettingsPanel {
                    Text(
                            stringResource(R.string.settings_permissions_none),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                permissionSpecs.forEach { spec ->
                    val enabled = isAppPermissionGranted(context, spec.permission)
                    SettingsRowSurface(
                        modifier = Modifier
                            .testTag("options-permission-${spec.permission}")
                            .clickable {
                                runCatching {
                                    context.startActivity(spec.settingsIntent(context))
                                }
                            }
                    ) {
                        ListItem(
                            headlineContent = { Text(stringResource(spec.titleRes)) },
                            supportingContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(stringResource(spec.summaryRes))
                                    Text(
                                        stringResource(
                                            if (enabled) {
                                                R.string.settings_permissions_enabled
                                            } else {
                                                R.string.settings_permissions_not_enabled
                                            }
                                        ),
                                        color = if (enabled) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            },
                            trailingContent = {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null
                                )
                            },
                            colors = ListItemDefaults.colors(
                                containerColor = Color.Transparent
                            )
                        )
                    }
                }
            }
        }
    }

    when (openDialog) {
        OptionsDialog.THEME -> AppPreferenceChoiceDialog(
            title = stringResource(R.string.settings_theme),
            choices = AppThemeMode.values().toList(),
            selected = preferences.themeMode,
            label = { themeLabels.getValue(it) },
            onSelect = {
                onPreferencesChange(preferences.copy(themeMode = it))
                openDialog = null
            },
            onDismiss = { openDialog = null }
        )
        OptionsDialog.OPENING_SCREEN -> AppPreferenceChoiceDialog(
            title = stringResource(R.string.settings_opening_screen),
            choices = DefaultOpeningScreen.values().toList(),
            selected = preferences.defaultOpeningScreen,
            label = { openingScreenLabels.getValue(it) },
            onSelect = {
                onPreferencesChange(preferences.copy(defaultOpeningScreen = it))
                openDialog = null
            },
            onDismiss = { openDialog = null }
        )
        OptionsDialog.TABLET_MODE -> AppPreferenceChoiceDialog(
            title = stringResource(R.string.settings_tablet_mode),
            choices = TabletLayoutMode.values().toList(),
            selected = preferences.tabletLayoutMode,
            label = { tabletModeLabels.getValue(it) },
            onSelect = {
                onPreferencesChange(preferences.copy(tabletLayoutMode = it))
                openDialog = null
            },
            onDismiss = { openDialog = null }
        )
        OptionsDialog.LIBRARY_CARD_SIZE -> AppPreferenceChoiceDialog(
            title = stringResource(R.string.settings_library_card_size),
            choices = LibraryCardSize.values().toList(),
            selected = preferences.libraryCardSize,
            label = { libraryCardSizeLabels.getValue(it) },
            onSelect = {
                onPreferencesChange(preferences.copy(libraryCardSize = it))
                openDialog = null
            },
            onDismiss = { openDialog = null }
        )
        OptionsDialog.CELLULAR_DOWNLOADS -> AppPreferenceChoiceDialog(
            title = stringResource(R.string.settings_cellular_downloads),
            choices = CellularDownloadPolicy.values().toList(),
            selected = preferences.cellularDownloadPolicy,
            label = { cellularDownloadLabels.getValue(it) },
            onSelect = {
                onPreferencesChange(preferences.copy(cellularDownloadPolicy = it))
                openDialog = null
            },
            onDismiss = { openDialog = null }
        )
        OptionsDialog.BACKGROUND_REFRESH -> AppPreferenceChoiceDialog(
            title = stringResource(R.string.settings_background_refresh),
            choices = BackgroundRefreshNetworkPolicy.values().toList(),
            selected = preferences.backgroundRefreshNetworkPolicy,
            label = { backgroundRefreshLabels.getValue(it) },
            onSelect = {
                onPreferencesChange(preferences.copy(backgroundRefreshNetworkPolicy = it))
                openDialog = null
            },
            onDismiss = { openDialog = null }
        )
        OptionsDialog.LANGUAGE -> AppPreferenceChoiceDialog(
            title = stringResource(R.string.settings_language),
            choices = AppLocale.choices,
            selected = languageTag,
            label = { tag -> languageLabels[tag] ?: tag },
            onSelect = { tag ->
                val changed = tag != languageTag
                AppLocale.writeTag(context, tag)
                languageTag = tag
                openDialog = null
                if (changed) {
                    // Let the AlertDialog window finish dismissing before recreating the
                    // activity. Recreating while it is still attached can leave a ghost
                    // dialog window whose touch region swallows or leaks taps.
                    val activity = context.findActivity()
                    activity?.window?.decorView?.postDelayed({
                        if (!activity.isFinishing && !activity.isDestroyed) activity.recreate()
                    }, 250L)
                }
            },
            onDismiss = { openDialog = null }
        )
        OptionsDialog.CLEAR_CACHE -> AlertDialog(
            onDismissRequest = { openDialog = null },
            title = { Text(stringResource(R.string.settings_clear_cache_title)) },
            text = { Text(stringResource(R.string.settings_clear_cache_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        openDialog = null
                        isClearingCache = true
                        storageMessage = null
                        scope.launch {
                            runCatching { onClearCache() }
                                .onSuccess {
                                    storageMessage =
                                        context.getString(R.string.settings_cache_cleared)
                                    storageRefreshKey += 1
                                }
                                .onFailure {
                                    storageMessage =
                                        context.getString(R.string.settings_cache_clear_failed)
                                }
                            isClearingCache = false
                        }
                    },
                    modifier = Modifier.testTag("confirm-clear-cache")
                ) { Text(stringResource(R.string.settings_clear_cache)) }
            },
            dismissButton = {
                TextButton(onClick = { openDialog = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
        null -> Unit
    }

    if (showClearDownloadedBooks) {
        AlertDialog(
            onDismissRequest = { showClearDownloadedBooks = false },
            title = { Text(stringResource(R.string.settings_remove_downloaded_books_title)) },
            text = {
                Text(stringResource(R.string.settings_remove_downloaded_books_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDownloadedBooks = false
                        isClearingDownloadedBooks = true
                        scope.launch {
                            val result = forgettingLocalBooksShelf {
                                clearLocalCopiesForServer(context, serverUrl)
                            }
                            storageMessage = buildString {
                                append(
                                    context.getString(
                                        R.string.settings_removed_files,
                                        result.removedCount,
                                        formatByteSize(result.removedBytes)
                                    )
                                )
                                if (result.keptActiveCount > 0) {
                                    append(
                                        context.getString(
                                            R.string.settings_removed_kept_active,
                                            result.keptActiveCount
                                        )
                                    )
                                }
                                if (result.failedCount > 0) {
                                    append(
                                        context.getString(
                                            R.string.settings_removed_failed,
                                            result.failedCount
                                        )
                                    )
                                }
                            }
                            isClearingDownloadedBooks = false
                            storageRefreshKey += 1
                        }
                    },
                    modifier = Modifier.testTag("confirm-clear-downloaded-books")
                ) { Text(stringResource(R.string.settings_remove_local_copies)) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDownloadedBooks = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutomaticBookDownloadConfiguration(
    policy: AutomaticDownloadPolicy,
    libraries: List<LibrarySummary>,
    downloadLocationName: String? = null,
    status: AutomaticDownloadStatus,
    onPolicyChange: (AutomaticDownloadPolicy) -> Unit,
    ownerIsCurrent: (AutomaticDownloadOwnerKey) -> Boolean = { true },
    onSyncNow: () -> Unit,
    onCancel: () -> Unit
) {
    val ownerKey = policy.ownerKey()
    val context = LocalContext.current
    val resolvedDownloadLocationName = downloadLocationName ?: stringResource(
        R.string.settings_download_location_internal
    )
    var reserveText by remember(ownerKey) {
        mutableStateOf(formatAutomaticDownloadGiB(policy.reserveBytes))
    }
    var maximumText by remember(ownerKey) {
        mutableStateOf(formatAutomaticDownloadGiB(policy.maximumBytes))
    }
    var limitError by remember(ownerKey) { mutableStateOf(false) }
    var activationError by remember(ownerKey) { mutableStateOf<String?>(null) }
    var pendingConfirmation by remember(ownerKey) {
        mutableStateOf<AutomaticDownloadConfirmation?>(null)
    }
    val hasScope = policy.scope == AutomaticDownloadScope.ALL_LIBRARIES ||
        policy.selectedLibraryIds.isNotEmpty()
    val isRunning = status.state == AutomaticDownloadRunState.RUNNING
    fun policyWithEditedLimits(base: AutomaticDownloadPolicy): AutomaticDownloadPolicy? {
        val reserve = parseAutomaticDownloadGiB(reserveText)
        val maximum = parseAutomaticDownloadGiB(maximumText)
        if (reserve == null || maximum == null) {
            limitError = true
            return null
        }
        return base.copy(reserveBytes = reserve, maximumBytes = maximum)
    }

    fun requestRiskyChange(candidate: AutomaticDownloadPolicy) {
        val risks = automaticDownloadRiskyChanges(policy, candidate)
        if (automaticDownloadChangeRequiresConfirmation(policy, risks)) {
            pendingConfirmation = AutomaticDownloadConfirmation.RiskyChange(candidate, risks)
        } else {
            onPolicyChange(candidate)
        }
    }

    fun applyConfirmedPolicy(candidate: AutomaticDownloadPolicy) {
        val candidateOwner = candidate.ownerKey()
        if (!automaticDownloadOwnersMatch(candidateOwner, ownerKey) ||
            !ownerIsCurrent(candidateOwner)
        ) {
            pendingConfirmation = null
            activationError = context.getString(R.string.settings_profile_changed)
            return
        }
        onPolicyChange(candidate)
        reserveText = formatAutomaticDownloadGiB(candidate.reserveBytes)
        maximumText = formatAutomaticDownloadGiB(candidate.maximumBytes)
        pendingConfirmation = null
    }
    SettingsGroup(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("options-automatic-book-downloads"),
        title = stringResource(R.string.settings_auto_download_title)
    ) {
        SettingsPanel {
            Text(
                stringResource(R.string.settings_auto_download_summary),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        SettingsSwitchRow(
            title = stringResource(R.string.settings_auto_download_enable),
            description = stringResource(R.string.settings_auto_download_enable_summary),
            checked = policy.enabled,
            modifier = Modifier.testTag("automatic-download-enabled"),
            onCheckedChange = { enabled ->
                activationError = null
                if (!enabled) {
                    pendingConfirmation = null
                    onPolicyChange(policy.copy(enabled = false))
                } else {
                    val candidate = policyWithEditedLimits(policy.copy(enabled = true))
                    when {
                        candidate == null -> Unit
                        !candidate.hasAutomaticDownloadScope() -> {
                            activationError = context.getString(
                                R.string.settings_auto_download_scope_required
                            )
                        }
                        else -> {
                            pendingConfirmation = AutomaticDownloadConfirmation.EnableReview(candidate)
                        }
                    }
                }
            }
        )
        activationError?.let {
            SettingsPanel {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("automatic-download-activation-error")
                )
            }
        }
        SettingsPanel(title = stringResource(R.string.settings_auto_download_scope)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = policy.scope == AutomaticDownloadScope.SELECTED_LIBRARIES,
                    onClick = {
                        onPolicyChange(policy.copy(scope = AutomaticDownloadScope.SELECTED_LIBRARIES))
                    },
                    label = {
                        Text(stringResource(R.string.settings_auto_download_scope_selected))
                    },
                    modifier = Modifier.testTag("automatic-download-scope-selected")
                )
                FilterChip(
                    selected = policy.scope == AutomaticDownloadScope.ALL_LIBRARIES,
                    onClick = {
                        onPolicyChange(policy.copy(scope = AutomaticDownloadScope.ALL_LIBRARIES))
                    },
                    label = { Text(stringResource(R.string.settings_auto_download_scope_all)) },
                    modifier = Modifier.testTag("automatic-download-scope-all")
                )
            }
            if (policy.scope == AutomaticDownloadScope.SELECTED_LIBRARIES) {
                if (libraries.isEmpty()) {
                    Text(
                        stringResource(R.string.settings_no_libraries),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        libraries.forEach { library ->
                            FilterChip(
                                selected = library.id in policy.selectedLibraryIds,
                                onClick = {
                                    val next = if (library.id in policy.selectedLibraryIds) {
                                        policy.selectedLibraryIds - library.id
                                    } else {
                                        policy.selectedLibraryIds + library.id
                                    }
                                    onPolicyChange(policy.copy(selectedLibraryIds = next))
                                },
                                label = { Text(library.name) },
                                modifier = Modifier.testTag(
                                    "automatic-download-library-${library.id}"
                                )
                            )
                        }
                    }
                }
            } else {
                Text(
                    stringResource(R.string.settings_auto_download_new_libraries),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        SettingsPanel(title = stringResource(R.string.settings_auto_download_initial)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = policy.initialMode ==
                        AutomaticDownloadInitialMode.EXISTING_AND_FUTURE,
                    onClick = {
                        onPolicyChange(
                            policy.copy(
                                initialMode = AutomaticDownloadInitialMode.EXISTING_AND_FUTURE
                            )
                        )
                    },
                    label = {
                        Text(stringResource(R.string.settings_auto_download_existing_and_future))
                    }
                )
                FilterChip(
                    selected = policy.initialMode == AutomaticDownloadInitialMode.NEW_BOOKS_ONLY,
                    onClick = {
                        onPolicyChange(
                            policy.copy(initialMode = AutomaticDownloadInitialMode.NEW_BOOKS_ONLY)
                        )
                    },
                    label = { Text(stringResource(R.string.settings_auto_download_new_books)) }
                )
            }
            if (policy.initialMode == AutomaticDownloadInitialMode.NEW_BOOKS_ONLY) {
                Text(
                    stringResource(R.string.settings_auto_download_new_books_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        SettingsSwitchRow(
            title = stringResource(R.string.settings_auto_download_every_copy),
            description = stringResource(R.string.settings_auto_download_every_copy_summary),
            checked = policy.allReadableCopies,
            modifier = Modifier.testTag("automatic-download-all-copies"),
            onCheckedChange = { onPolicyChange(policy.copy(allReadableCopies = it)) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings_auto_download_unmetered),
            description = stringResource(R.string.settings_auto_download_unmetered_summary),
            checked = policy.unmeteredOnly,
            modifier = Modifier.testTag("automatic-download-unmetered"),
            onCheckedChange = { requestRiskyChange(policy.copy(unmeteredOnly = it)) }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings_auto_download_charging),
            description = stringResource(R.string.settings_auto_download_charging_summary),
            checked = policy.chargingRequired,
            modifier = Modifier.testTag("automatic-download-charging"),
            onCheckedChange = { requestRiskyChange(policy.copy(chargingRequired = it)) }
        )
        SettingsPanel(title = stringResource(R.string.settings_auto_download_storage_limits)) {
            Text(
                stringResource(R.string.settings_auto_download_zero_disables),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = reserveText,
                onValueChange = { reserveText = it; limitError = false },
                label = {
                    Text(stringResource(R.string.settings_auto_download_reserve_label))
                },
                suffix = { Text("GB") },
                singleLine = true,
                isError = limitError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().testTag("automatic-download-reserve")
            )
            OutlinedTextField(
                value = maximumText,
                onValueChange = { maximumText = it; limitError = false },
                label = {
                    Text(stringResource(R.string.settings_auto_download_maximum_label))
                },
                suffix = { Text("GB") },
                singleLine = true,
                isError = limitError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().testTag("automatic-download-maximum")
            )
            TextButton(
                onClick = {
                    val reserve = parseAutomaticDownloadGiB(reserveText)
                    val maximum = parseAutomaticDownloadGiB(maximumText)
                    if (reserve == null || maximum == null) {
                        limitError = true
                    } else {
                        onPolicyChange(
                            policy.copy(reserveBytes = reserve, maximumBytes = maximum)
                        )
                        reserveText = formatAutomaticDownloadGiB(reserve)
                        maximumText = formatAutomaticDownloadGiB(maximum)
                    }
                },
                modifier = Modifier.testTag("automatic-download-save-limits")
            ) { Text(stringResource(R.string.settings_auto_download_save_limits)) }
            if (limitError) {
                Text(
                    stringResource(R.string.settings_auto_download_limit_error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        SettingsSwitchRow(
            title = stringResource(R.string.settings_auto_download_removal),
            description = stringResource(R.string.settings_auto_download_removal_summary),
            checked = policy.automaticRemovalEnabled,
            modifier = Modifier.testTag("automatic-download-removal"),
            onCheckedChange = { enabled ->
                val candidate = if (enabled) {
                    policyWithEditedLimits(policy.copy(automaticRemovalEnabled = true))
                } else {
                    policy.copy(automaticRemovalEnabled = false)
                }
                if (candidate != null) requestRiskyChange(candidate)
            }
        )
        SettingsPanel {
            if (isRunning) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            status.localizedMessage(context)?.let { message ->
                Text(
                    message,
                    color = if (status.state == AutomaticDownloadRunState.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (status.checked > 0 || status.queued > 0 || status.failed > 0) {
                Text(
                    stringResource(
                        R.string.settings_auto_download_progress,
                        status.checked,
                        status.queued,
                        status.skipped,
                        status.failed
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSyncNow,
                    enabled = policy.enabled && hasScope && !isRunning,
                    modifier = Modifier.testTag("automatic-download-sync-now")
                ) { Text(stringResource(R.string.settings_auto_download_sync_next)) }
                if (isRunning) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("automatic-download-cancel")
                    ) { Text(stringResource(R.string.common_cancel)) }
                }
            }
            Text(
                stringResource(R.string.settings_auto_download_pass_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    when (val confirmation = pendingConfirmation) {
        is AutomaticDownloadConfirmation.EnableReview -> {
            AlertDialog(
                onDismissRequest = { pendingConfirmation = null },
                title = { Text(stringResource(R.string.settings_auto_download_review_title)) },
                text = {
                    Column(
                        modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        automaticDownloadLocalizedReviewLines(
                            confirmation.policy,
                            libraries,
                            resolvedDownloadLocationName
                        ).forEach { line ->
                            Text(line)
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingConfirmation = AutomaticDownloadConfirmation.EnableConsent(
                                confirmation.policy
                            )
                        },
                        modifier = Modifier.testTag("automatic-download-review-continue")
                    ) { Text(stringResource(R.string.common_continue)) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingConfirmation = null }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                },
                modifier = Modifier.testTag("automatic-download-review-dialog")
            )
        }
        is AutomaticDownloadConfirmation.EnableConsent -> {
            AlertDialog(
                onDismissRequest = { pendingConfirmation = null },
                title = { Text(stringResource(R.string.settings_auto_download_consent_title)) },
                text = {
                    Text(stringResource(R.string.settings_auto_download_consent_text))
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            applyConfirmedPolicy(confirmation.policy)
                        },
                        modifier = Modifier.testTag("automatic-download-confirm-enable")
                    ) { Text(stringResource(R.string.settings_auto_download_consent_confirm)) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingConfirmation = null }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                },
                modifier = Modifier.testTag("automatic-download-consent-dialog")
            )
        }
        is AutomaticDownloadConfirmation.RiskyChange -> {
            AlertDialog(
                onDismissRequest = { pendingConfirmation = null },
                title = { Text(stringResource(R.string.settings_auto_download_risky_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        confirmation.risks.forEach { risk ->
                            Text(stringResource(risk.descriptionRes))
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            applyConfirmedPolicy(confirmation.policy)
                        },
                        modifier = Modifier.testTag("automatic-download-confirm-risky-change")
                    ) { Text(stringResource(R.string.settings_auto_download_apply)) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingConfirmation = null }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                },
                modifier = Modifier.testTag("automatic-download-risk-dialog")
            )
        }
        null -> Unit
    }
}

private sealed interface AutomaticDownloadConfirmation {
    val policy: AutomaticDownloadPolicy

    data class EnableReview(override val policy: AutomaticDownloadPolicy) :
        AutomaticDownloadConfirmation

    data class EnableConsent(override val policy: AutomaticDownloadPolicy) :
        AutomaticDownloadConfirmation

    data class RiskyChange(
        override val policy: AutomaticDownloadPolicy,
        val risks: List<AutomaticDownloadRisk>
    ) : AutomaticDownloadConfirmation
}

internal enum class AutomaticDownloadRisk(@StringRes val descriptionRes: Int) {
    AUTOMATIC_REMOVAL(R.string.settings_auto_download_risk_removal),
    METERED_NETWORK(R.string.settings_auto_download_risk_metered),
    NOT_CHARGING(R.string.settings_auto_download_risk_charging)
}

internal fun automaticDownloadRiskyChanges(
    current: AutomaticDownloadPolicy,
    candidate: AutomaticDownloadPolicy
): List<AutomaticDownloadRisk> = buildList {
    if (!current.automaticRemovalEnabled && candidate.automaticRemovalEnabled) {
        add(AutomaticDownloadRisk.AUTOMATIC_REMOVAL)
    }
    if (current.unmeteredOnly && !candidate.unmeteredOnly) {
        add(AutomaticDownloadRisk.METERED_NETWORK)
    }
    if (current.chargingRequired && !candidate.chargingRequired) {
        add(AutomaticDownloadRisk.NOT_CHARGING)
    }
}

internal fun automaticDownloadChangeRequiresConfirmation(
    current: AutomaticDownloadPolicy,
    risks: List<AutomaticDownloadRisk>
): Boolean = AutomaticDownloadRisk.AUTOMATIC_REMOVAL in risks ||
    (current.enabled && risks.isNotEmpty())

internal fun AutomaticDownloadPolicy.hasAutomaticDownloadScope(): Boolean =
    scope == AutomaticDownloadScope.ALL_LIBRARIES || selectedLibraryIds.isNotEmpty()

@Composable
private fun automaticDownloadLocalizedReviewLines(
    policy: AutomaticDownloadPolicy,
    libraries: List<LibrarySummary>,
    downloadLocationName: String
): List<String> {
    val libraryNames = libraries.associate { it.id to it.name }
    val scopeLine = if (policy.scope == AutomaticDownloadScope.ALL_LIBRARIES) {
        stringResource(R.string.settings_auto_download_review_libraries_all)
    } else {
        val selected = policy.selectedLibraryIds.sorted().map { libraryNames[it] ?: it }
        stringResource(
            R.string.settings_auto_download_review_libraries_selected,
            selected.joinToString()
        )
    }
    val maximumLimit = localizedAutomaticDownloadLimit(policy.maximumBytes)
    val reserveLimit = localizedAutomaticDownloadLimit(policy.reserveBytes)
    return listOf(
        scopeLine,
        stringResource(
            if (policy.initialMode == AutomaticDownloadInitialMode.EXISTING_AND_FUTURE) {
                R.string.settings_auto_download_review_books_existing
            } else {
                R.string.settings_auto_download_review_books_new
            }
        ),
        stringResource(
            if (policy.allReadableCopies) {
                R.string.settings_auto_download_review_copies_all
            } else {
                R.string.settings_auto_download_review_copies_preferred
            }
        ),
        stringResource(
            if (policy.unmeteredOnly) {
                R.string.settings_auto_download_review_network_unmetered
            } else {
                R.string.settings_auto_download_review_network_any
            }
        ),
        stringResource(
            if (policy.chargingRequired) {
                R.string.settings_auto_download_review_power_charging
            } else {
                R.string.settings_auto_download_review_power_any
            }
        ),
        stringResource(
            R.string.settings_auto_download_review_location,
            downloadLocationName
        ),
        stringResource(
            R.string.settings_auto_download_review_max_storage,
            maximumLimit
        ),
        stringResource(
            R.string.settings_auto_download_review_reserved_space,
            reserveLimit
        ),
        stringResource(
            if (policy.automaticRemovalEnabled) {
                R.string.settings_auto_download_review_cleanup_enabled
            } else {
                R.string.settings_auto_download_review_cleanup_disabled
            }
        )
    )
}

@Composable
private fun localizedAutomaticDownloadLimit(bytes: Long): String = if (bytes <= 0L) {
    stringResource(R.string.settings_auto_download_review_no_limit)
} else {
    stringResource(
        R.string.settings_auto_download_review_limit_gb,
        formatAutomaticDownloadGiB(bytes)
    )
}

internal fun automaticDownloadReviewLines(
    policy: AutomaticDownloadPolicy,
    libraries: List<LibrarySummary>,
    downloadLocationName: String = "Internal app storage"
): List<String> {
    val libraryNames = libraries.associate { it.id to it.name }
    val scopeSummary = if (policy.scope == AutomaticDownloadScope.ALL_LIBRARIES) {
        "Libraries: All current and future libraries"
    } else {
        val selected = policy.selectedLibraryIds.sorted().map { libraryNames[it] ?: it }
        "Libraries: ${selected.joinToString()}"
    }
    return listOf(
        scopeSummary,
        "Books: " + if (policy.initialMode == AutomaticDownloadInitialMode.EXISTING_AND_FUTURE) {
            "Existing and future books"
        } else {
            "New books only"
        },
        "Copies per book: " + if (policy.allReadableCopies) {
            "Every readable copy"
        } else {
            "Preferred readable copy"
        },
        "Network: " + if (policy.unmeteredOnly) {
            "Unmetered only"
        } else {
            "Any connected network (cellular policy still applies)"
        },
        "Power: " + if (policy.chargingRequired) "Only while charging" else "Charging not required",
        "Download location: $downloadLocationName",
        "Maximum local-book storage: ${formatAutomaticDownloadLimit(policy.maximumBytes)}",
        "Reserved minimum free space: ${formatAutomaticDownloadLimit(policy.reserveBytes)}",
        "Automatic cleanup: " + if (policy.automaticRemovalEnabled) "Enabled" else "Disabled"
    )
}

private fun formatAutomaticDownloadLimit(bytes: Long): String =
    if (bytes <= 0L) "No limit" else "${formatAutomaticDownloadGiB(bytes)} GB"

internal fun parseAutomaticDownloadGiB(value: String): Long? {
    val gib = value.trim().toDoubleOrNull()
        ?.takeIf { it.isFinite() && it in 0.0..2048.0 }
        ?: return null
    val bytes = (gib * 1024.0 * 1024.0 * 1024.0).toLong()
    return bytes.takeIf { gib == 0.0 || it > 0L }
}

internal fun formatAutomaticDownloadGiB(bytes: Long): String {
    return BigDecimal.valueOf(bytes.coerceAtLeast(0L))
        .divide(BigDecimal.valueOf(1024L * 1024L * 1024L), 6, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfflineLibraryCacheConfiguration(
    preferences: AppPreferences,
    libraries: List<LibrarySummary>,
    status: OfflineCacheStatus,
    onPreferencesChange: (AppPreferences) -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onClear: () -> Unit
) {
    val context = LocalContext.current
    val selectedIds = preferences.offlineCacheLibraryIds
    val hasContentType = preferences.offlineCacheDetailsEnabled || preferences.offlineCacheCoversEnabled
    val isRunning = status.state == OfflineCacheRunState.RUNNING
    SettingsGroup(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("options-offline-cache"),
        title = stringResource(R.string.settings_offline_cache_title)
    ) {
        SettingsPanel {
            Text(
                stringResource(R.string.settings_offline_cache_summary),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        SettingsPanel(title = stringResource(R.string.settings_libraries)) {
            if (libraries.isEmpty()) {
                Text(
                    stringResource(R.string.settings_no_libraries),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    libraries.forEach { library ->
                        FilterChip(
                            selected = library.id in selectedIds,
                            onClick = {
                                val updated = if (library.id in selectedIds) {
                                    selectedIds - library.id
                                } else {
                                    selectedIds + library.id
                                }
                                onPreferencesChange(preferences.copy(offlineCacheLibraryIds = updated))
                            },
                            label = { Text(library.name) },
                            modifier = Modifier.testTag("offline-cache-library-${library.id}")
                        )
                    }
                }
            }
        }
        SettingsSwitchRow(
            title = stringResource(R.string.settings_offline_cache_book_details),
            description = stringResource(R.string.settings_offline_cache_book_details_summary),
            checked = preferences.offlineCacheDetailsEnabled,
            modifier = Modifier.testTag("offline-cache-details"),
            onCheckedChange = {
                onPreferencesChange(preferences.copy(offlineCacheDetailsEnabled = it))
            }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings_offline_cache_covers),
            description = stringResource(R.string.settings_offline_cache_covers_summary),
            checked = preferences.offlineCacheCoversEnabled,
            modifier = Modifier.testTag("offline-cache-covers"),
            onCheckedChange = {
                onPreferencesChange(preferences.copy(offlineCacheCoversEnabled = it))
            }
        )
        SettingsSwitchRow(
            title = stringResource(R.string.settings_offline_cache_auto_refresh),
            description = stringResource(R.string.settings_offline_cache_auto_refresh_summary),
            checked = preferences.offlineCacheAutoRefreshEnabled,
            modifier = Modifier.testTag("offline-cache-auto-refresh"),
            onCheckedChange = {
                onPreferencesChange(preferences.copy(offlineCacheAutoRefreshEnabled = it))
            }
        )
        SettingsPanel {
            if (isRunning) {
                if (status.total > 0) {
                    LinearProgressIndicator(
                        progress = { (status.processed.toFloat() / status.total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().testTag("offline-cache-progress")
                    )
                    Text(
                        stringResource(
                            R.string.settings_offline_cache_progress,
                            status.processed,
                            status.total
                        )
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.settings_offline_cache_refreshing))
                }
            } else if (status.state != OfflineCacheRunState.IDLE) {
                val checkedFallback = stringResource(
                    R.string.settings_offline_cache_books_checked,
                    status.processed
                )
                Text(
                    status.localizedMessage(context) ?: checkedFallback,
                    color = if (status.state == OfflineCacheRunState.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                if (status.unavailable > 0 || status.failed > 0) {
                    Text(
                        stringResource(
                            R.string.settings_offline_cache_unavailable_failed,
                            status.unavailable,
                            status.failed
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onStart,
                    enabled = !isRunning && selectedIds.isNotEmpty() && hasContentType,
                    modifier = Modifier.testTag("offline-cache-update")
                ) { Text(stringResource(R.string.settings_offline_cache_update_now)) }
                if (isRunning) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("offline-cache-cancel")
                    ) { Text(stringResource(R.string.common_cancel)) }
                }
                TextButton(
                    onClick = onClear,
                    enabled = !isRunning,
                    modifier = Modifier.testTag("offline-cache-clear")
                ) { Text(stringResource(R.string.settings_offline_cache_clear)) }
            }
        }
    }
}

private enum class PageMarginSide(@StringRes val labelRes: Int) {
    TOP(R.string.settings_margin_top),
    BOTTOM(R.string.settings_margin_bottom),
    LEFT(R.string.settings_margin_left),
    RIGHT(R.string.settings_margin_right)
}

@Composable
private fun CollapsibleReaderSettingsGroup(
    title: String,
    testTag: String,
    initiallyExpanded: Boolean = false,
    visible: Boolean = true,
    headerVisible: Boolean = true,
    content: @Composable () -> Unit
) {
    if (!visible) return
    var expanded by remember(initiallyExpanded) { mutableStateOf(initiallyExpanded) }
    if (headerVisible) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .testTag(testTag)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = stringResource(
                        if (expanded) R.string.settings_reader_group_collapse
                        else R.string.settings_reader_group_expand,
                        title
                    )
                )
            }
        }
    }
    if (expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun <T> ReaderChoiceDropdown(
    selectedLabel: String,
    testTag: String,
    options: List<Pair<T, String>>,
    optionTestTag: (T) -> String,
    onSelected: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().testTag(testTag)
        ) {
            Text(selectedLabel, modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        expanded = false
                        onSelected(value)
                    },
                    modifier = Modifier.testTag(optionTestTag(value))
                )
            }
        }
    }
}

@Composable
private fun ReaderPageMarginsSettings(
    padding: EpubPaddingPercentages,
    marginTapZoneExclusionPercent: Int,
    testTagPrefix: String,
    asSettingsPanelLabel: Boolean = false,
    onPaddingChange: (EpubPaddingPercentages) -> Unit,
    onMarginTapZoneExclusionChange: (Int) -> Unit
) {
    Text(
        stringResource(R.string.settings_page_margins),
        color = if (asSettingsPanelLabel) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Unspecified
        },
        style = if (asSettingsPanelLabel) {
            MaterialTheme.typography.titleSmall
        } else {
            MaterialTheme.typography.titleMedium
        }
    )
    PageMarginSide.values().forEach { side ->
        val margin = when (side) {
            PageMarginSide.TOP -> padding.top
            PageMarginSide.BOTTOM -> padding.bottom
            PageMarginSide.LEFT -> padding.left
            PageMarginSide.RIGHT -> padding.right
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val sideLabel = stringResource(side.labelRes)
            Text(
                stringResource(R.string.settings_margin_percent, sideLabel, margin.toInt()),
                style = MaterialTheme.typography.bodySmall
            )
            Slider(
                value = margin,
                onValueChange = { next ->
                    val updated = when (side) {
                        PageMarginSide.TOP -> padding.copy(top = next)
                        PageMarginSide.BOTTOM -> padding.copy(bottom = next)
                        PageMarginSide.LEFT -> padding.copy(left = next)
                        PageMarginSide.RIGHT -> padding.copy(right = next)
                    }
                    onPaddingChange(updated)
                },
                valueRange = 0f..100f,
                steps = 19,
                modifier = Modifier.testTag("$testTagPrefix-margin-${side.name.lowercase()}")
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(
                R.string.settings_margin_tap_zone_exclusion,
                marginTapZoneExclusionPercent
            ),
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            stringResource(R.string.settings_margin_tap_zone_exclusion_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = marginTapZoneExclusionPercent.toFloat(),
            onValueChange = { next ->
                onMarginTapZoneExclusionChange(
                    normalizedReaderMarginTapZoneExclusionPercent(next.roundToInt())
                )
            },
            valueRange = 0f..100f,
            steps = 19,
            modifier = Modifier.testTag("$testTagPrefix-margin-tap-zone-exclusion")
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderSettingsConfiguration(
    libraries: List<LibrarySummary>,
    selectedLibraryId: String?,
    preferences: LibraryReaderPreferences?,
    onLibrarySelected: (String) -> Unit,
    onPreferencesChange: (String, LibraryReaderPreferences) -> Unit
) {
    val selectedLibrary = libraries.firstOrNull { it.id == selectedLibraryId }
    val value = preferences ?: LibraryReaderPreferences()
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsGroup {
            SettingsDropdownRow(
                title = stringResource(R.string.browse_choose_library),
                selectedLabel = selectedLibrary?.name
                    ?: stringResource(R.string.settings_no_libraries),
                summary = stringResource(R.string.settings_library_reader_profile_summary),
                testTag = "options-reading-library",
                options = libraries.map { it.id to it.name },
                optionTestTag = { libraryId -> "options-reading-library-$libraryId" },
                onSelected = onLibrarySelected,
                enabled = libraries.isNotEmpty()
            )
        }
        if (selectedLibrary != null) {
            Text(
                stringResource(R.string.settings_reading_config_eyebrow),
                modifier = Modifier
                    .padding(top = 16.dp, bottom = 8.dp)
                    .semantics { heading() },
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleSmall
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            SettingsCollapsibleGroup(
                title = stringResource(R.string.settings_reader_group_navigation_and_tap_zones),
                testTag = "options-reading-section-navigation"
            ) {
            SettingsSwitchRow(
                title = stringResource(R.string.settings_volume_page_navigation),
                description = stringResource(R.string.settings_volume_page_navigation_summary),
                checked = value.volumeButtonPageNavigation,
                modifier = Modifier.testTag("options-reading-volume-button-navigation"),
                onCheckedChange = { enabled ->
                    onPreferencesChange(
                        selectedLibrary.id,
                        value.copy(volumeButtonPageNavigation = enabled)
                    )
                }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_swap_volume_buttons),
                description = stringResource(R.string.settings_swap_volume_buttons_summary),
                checked = value.reverseVolumeButtonNavigation,
                enabled = value.volumeButtonPageNavigation,
                modifier = Modifier.testTag("options-reading-reverse-volume-button-navigation"),
                onCheckedChange = { reversed ->
                    onPreferencesChange(
                        selectedLibrary.id,
                        value.copy(reverseVolumeButtonNavigation = reversed)
                    )
                }
            )
            SettingsDropdownRow(
                title = stringResource(R.string.settings_reading_direction),
                selectedLabel = stringResource(value.readingDirection.displayNameRes),
                testTag = "options-reading-direction-dropdown",
                options = LibraryReadingDirection.values().map { it to stringResource(it.displayNameRes) },
                optionTestTag = { direction ->
                    "options-reading-direction-${direction.name.lowercase()}"
                },
                onSelected = { direction ->
                    onPreferencesChange(
                        selectedLibrary.id,
                        value.copy(readingDirection = direction)
                    )
                }
            )
            SettingsPanel {
            ReaderLayoutModeSettings(
                formatLabel = "EPUB",
                layoutMode = value.epubLayoutMode,
                testTagPrefix = "options-reading-epub",
                asSettingsPanelLabel = true,
                onLayoutModeChange = { mode ->
                    onPreferencesChange(selectedLibrary.id, value.copy(epubLayoutMode = mode))
                }
            )
            }
            SettingsPanel {
            ReaderLayoutModeSettings(
                formatLabel = "PDF",
                layoutMode = value.pdfLayoutMode,
                testTagPrefix = "options-reading-pdf",
                asSettingsPanelLabel = true,
                onLayoutModeChange = { mode ->
                    onPreferencesChange(selectedLibrary.id, value.copy(pdfLayoutMode = mode))
                }
            )
            }
            SettingsPanel {
            ReaderLayoutModeSettings(
                formatLabel = "CBR/CBZ",
                layoutMode = value.comicLayoutMode,
                testTagPrefix = "options-reading-comic",
                asSettingsPanelLabel = true,
                onLayoutModeChange = { mode ->
                    onPreferencesChange(selectedLibrary.id, value.copy(comicLayoutMode = mode))
                }
            )
            }
            ReaderTapZoneSettings(
                value = value,
                onPreferencesChange = { next ->
                    onPreferencesChange(selectedLibrary.id, next)
                },
                testTagPrefix = "options-reading-tap-zone",
                asSettingsRows = true
            )
            }
            SettingsCollapsibleGroup(
                title = stringResource(R.string.settings_reader_group_display),
                testTag = "options-reading-section-display"
            ) {
            SettingsSwitchRow(
                title = stringResource(R.string.settings_show_header),
                description = stringResource(R.string.settings_show_header_summary),
                checked = value.showHeader,
                modifier = Modifier.testTag("options-reading-show-header"),
                onCheckedChange = { enabled ->
                    onPreferencesChange(
                        selectedLibrary.id,
                        value.copy(showHeader = enabled)
                    )
                }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_show_page_progress),
                description = stringResource(R.string.settings_show_page_progress_summary),
                checked = value.showPageProgress,
                modifier = Modifier.testTag("options-reading-show-page-progress"),
                onCheckedChange = { enabled ->
                    onPreferencesChange(
                        selectedLibrary.id,
                        value.copy(showPageProgress = enabled)
                    )
                }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_show_header_footer_borders),
                description = stringResource(
                    R.string.settings_show_header_footer_borders_summary
                ),
                checked = value.showHeaderFooterBorders,
                modifier = Modifier.testTag("options-reading-show-header-footer-borders"),
                onCheckedChange = { enabled ->
                    onPreferencesChange(
                        selectedLibrary.id,
                        value.copy(showHeaderFooterBorders = enabled)
                    )
                }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_prefer_server_progress),
                description = stringResource(R.string.settings_prefer_server_progress_summary),
                checked = value.preferServerProgressOnReopen,
                modifier = Modifier.testTag(
                    "options-reading-prefer-server-progress-on-reopen"
                ),
                onCheckedChange = { enabled ->
                    onPreferencesChange(
                        selectedLibrary.id,
                        value.copy(preferServerProgressOnReopen = enabled)
                    )
                }
            )
            }
            SettingsCollapsibleGroup(
                title = stringResource(R.string.settings_reader_group_appearance),
                testTag = "options-reading-section-appearance"
            ) {
            ReaderAppearanceSettings(
                value = value,
                onPreferencesChange = { next ->
                    onPreferencesChange(selectedLibrary.id, next)
                },
                testTagPrefix = "options-reading",
                showOptionsTheme = true,
                showBackgroundTheme = true,
                asSettingsRows = true
            )
            ReaderTextColorSettings(
                value = value,
                onPreferencesChange = { next ->
                    onPreferencesChange(selectedLibrary.id, next)
                },
                testTagPrefix = "options-reading",
                asSettingsRows = true
            )
            }
            SettingsCollapsibleGroup(
                title = stringResource(R.string.settings_reader_group_typography),
                testTag = "options-reading-section-typography"
            ) {
            SettingsPanel {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        onPreferencesChange(
                            selectedLibrary.id,
                            value.copy(fontScale = value.fontScale - 0.1f)
                        )
                    },
                    modifier = Modifier.testTag("options-reading-font-decrease")
                ) { Text("A-") }
                Text(
                    stringResource(
                        R.string.settings_text_size,
                        formatEpubFontScale(value.fontScale)
                    ),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(
                    onClick = {
                        onPreferencesChange(
                            selectedLibrary.id,
                            value.copy(fontScale = value.fontScale + 0.1f)
                        )
                    },
                    modifier = Modifier.testTag("options-reading-font-increase")
                ) { Text("A+") }
            }
            }
            EpubTypesettingSettings(
                value = value,
                testTagPrefix = "options-reading-epub",
                onPreferencesChange = { next -> onPreferencesChange(selectedLibrary.id, next) },
                asSettingsRows = true
            )
            }
            SettingsCollapsibleGroup(
                title = stringResource(R.string.settings_reader_group_page_layout),
                testTag = "options-reading-section-page-layout"
            ) {
            SettingsPanel {
            ReaderPageMarginsSettings(
                padding = value.padding,
                marginTapZoneExclusionPercent =
                    value.marginTapZoneExclusionPercent,
                testTagPrefix = "options-reading",
                asSettingsPanelLabel = true,
                onPaddingChange = { padding ->
                    onPreferencesChange(selectedLibrary.id, value.copy(padding = padding))
                },
                onMarginTapZoneExclusionChange = { exclusionPercent ->
                    onPreferencesChange(
                        selectedLibrary.id,
                        value.copy(marginTapZoneExclusionPercent = exclusionPercent)
                    )
                }
            )
            }
            SettingsPanel {
            ReaderPageGapSettings(
                layoutMode = value.pdfLayoutMode,
                pageGapDp = value.pdfPageGapDp,
                testTagPrefix = "options-reading-pdf",
                onPageGapChange = { pageGapDp ->
                    onPreferencesChange(
                        selectedLibrary.id,
                        value.copy(pdfPageGapDp = pageGapDp)
                    )
                }
            )
            }
            SettingsPanel {
            ReaderPageGapSettings(
                layoutMode = value.comicLayoutMode,
                pageGapDp = value.comicPageGapDp,
                testTagPrefix = "options-reading-comic",
                onPageGapChange = { pageGapDp ->
                    onPreferencesChange(
                        selectedLibrary.id,
                        value.copy(comicPageGapDp = pageGapDp)
                    )
                }
            )
            }
            }
            SettingsCollapsibleGroup(
                title = stringResource(R.string.settings_reader_group_epub_options),
                testTag = "options-reading-section-epub"
            ) {
                ReaderSpreadSettings(
                    value = value,
                    // Shared by EPUB and comics: spreads apply while either format is paginated.
                    layoutMode = if (
                        value.epubLayoutMode == ReaderLayoutMode.PAGINATED ||
                        value.comicLayoutMode == ReaderLayoutMode.PAGINATED
                    ) ReaderLayoutMode.PAGINATED else ReaderLayoutMode.CONTINUOUS,
                    testTagPrefix = "options-reading",
                    showComicOptions = false,
                    onPreferencesChange = { next -> onPreferencesChange(selectedLibrary.id, next) },
                    asSettingsRows = true
                )
            }
            SettingsCollapsibleGroup(
                title = stringResource(R.string.settings_reader_group_pdf_options),
                testTag = "options-reading-section-pdf"
            ) {
                ReaderPdfPageFitSettings(
                    pageFit = value.pdfPageFit,
                    testTagPrefix = "options-reading-pdf",
                    onPageFitChange = { fit ->
                        onPreferencesChange(selectedLibrary.id, value.copy(pdfPageFit = fit))
                    }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_remove_page_gap),
                    description = stringResource(R.string.settings_remove_page_gap_summary),
                    checked = value.joinPdfFacingPages,
                    enabled = value.pdfLayoutMode == ReaderLayoutMode.PAGINATED,
                    modifier = Modifier.testTag("options-reading-pdf-join-facing-pages"),
                    onCheckedChange = { enabled ->
                        onPreferencesChange(selectedLibrary.id, value.copy(joinPdfFacingPages = enabled))
                    }
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_invert_pdf_colors),
                    description = stringResource(R.string.settings_invert_pdf_colors_summary),
                    checked = value.invertPdfColors,
                    modifier = Modifier.testTag("options-reading-pdf-invert-colors"),
                    onCheckedChange = { enabled ->
                        onPreferencesChange(selectedLibrary.id, value.copy(invertPdfColors = enabled))
                    }
                )
            }
            SettingsCollapsibleGroup(
                title = stringResource(R.string.settings_reader_group_comic_options),
                testTag = "options-reading-section-comic"
            ) {
                ReaderSpreadSettings(
                    value = value,
                    layoutMode = value.comicLayoutMode,
                    testTagPrefix = "options-reading-comic",
                    showComicOptions = true,
                    showTwoPageSpread = false,
                    onPreferencesChange = { next ->
                        onPreferencesChange(selectedLibrary.id, next)
                    },
                    asSettingsRows = true
                )
            }
            }
        }
    }
}

/** EPUB text alignment and hyphenation, shared by library settings and the in-book options. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpubTypesettingSettings(
    value: LibraryReaderPreferences,
    testTagPrefix: String,
    onPreferencesChange: (LibraryReaderPreferences) -> Unit,
    asSettingsRows: Boolean = false
) {
    if (asSettingsRows) {
        SettingsDropdownRow(
            title = stringResource(R.string.settings_text_alignment),
            selectedLabel = stringResource(value.textAlignment.displayNameRes),
            testTag = "$testTagPrefix-text-align-dropdown",
            options = EpubTextAlignment.values().map {
                it to stringResource(it.displayNameRes)
            },
            optionTestTag = { alignment ->
                "$testTagPrefix-text-align-${alignment.name.lowercase()}"
            },
            onSelected = { onPreferencesChange(value.copy(textAlignment = it)) }
        )
        SettingsDropdownRow(
            title = stringResource(R.string.settings_hyphenation),
            selectedLabel = stringResource(value.hyphenation.displayNameRes),
            testTag = "$testTagPrefix-hyphenation-dropdown",
            options = EpubHyphenation.values().map {
                it to stringResource(it.displayNameRes)
            },
            optionTestTag = { hyphenation ->
                "$testTagPrefix-hyphenation-${hyphenation.name.lowercase()}"
            },
            summary = stringResource(
                if (value.hyphenation == EpubHyphenation.AUTO) {
                    R.string.settings_hyphenation_auto_note
                } else {
                    R.string.settings_hyphenation_note
                }
            ),
            onSelected = { onPreferencesChange(value.copy(hyphenation = it)) }
        )
        return
    }
    Text(
        stringResource(R.string.settings_text_alignment),
        style = MaterialTheme.typography.titleMedium
    )
    ReaderChoiceDropdown(
        selectedLabel = stringResource(value.textAlignment.displayNameRes),
        testTag = "$testTagPrefix-text-align-dropdown",
        options = EpubTextAlignment.values().map { it to stringResource(it.displayNameRes) },
        optionTestTag = { alignment ->
            "$testTagPrefix-text-align-${alignment.name.lowercase()}"
        },
        onSelected = { onPreferencesChange(value.copy(textAlignment = it)) }
    )
    Text(
        stringResource(R.string.settings_hyphenation),
        style = MaterialTheme.typography.titleMedium
    )
    ReaderChoiceDropdown(
        selectedLabel = stringResource(value.hyphenation.displayNameRes),
        testTag = "$testTagPrefix-hyphenation-dropdown",
        options = EpubHyphenation.values().map { it to stringResource(it.displayNameRes) },
        optionTestTag = { hyphenation ->
            "$testTagPrefix-hyphenation-${hyphenation.name.lowercase()}"
        },
        onSelected = { onPreferencesChange(value.copy(hyphenation = it)) }
    )
    Text(
        stringResource(
            if (value.hyphenation == EpubHyphenation.AUTO) {
                R.string.settings_hyphenation_auto_note
            } else {
                R.string.settings_hyphenation_note
            }
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun ReaderPageGapSettings(
    layoutMode: ReaderLayoutMode,
    pageGapDp: Float,
    testTagPrefix: String,
    onPageGapChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(R.string.settings_continuous_page_gap, pageGapDp.toInt()),
            style = MaterialTheme.typography.bodySmall,
            color = if (layoutMode == ReaderLayoutMode.CONTINUOUS) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
        Slider(
            value = pageGapDp,
            onValueChange = onPageGapChange,
            enabled = layoutMode == ReaderLayoutMode.CONTINUOUS,
            valueRange = 0f..MAX_READER_PAGE_GAP_DP,
            steps = 11,
            modifier = Modifier.testTag("$testTagPrefix-page-gap")
        )
    }
}

@Composable
private fun ReaderPdfPageFitSettings(
    pageFit: PdfPageFit,
    testTagPrefix: String,
    onPageFitChange: (PdfPageFit) -> Unit
) {
    SettingsDropdownRow(
        title = stringResource(R.string.settings_pdf_page_fit),
        selectedLabel = stringResource(pageFit.displayNameRes),
        testTag = "$testTagPrefix-page-fit-dropdown",
        options = PdfPageFit.values().map { it to stringResource(it.displayNameRes) },
        optionTestTag = { fit -> "$testTagPrefix-page-fit-${fit.name.lowercase()}" },
        onSelected = onPageFitChange,
        summary = stringResource(
            when (pageFit) {
                PdfPageFit.WIDTH -> R.string.settings_pdf_page_fit_width_note
                PdfPageFit.HEIGHT -> R.string.settings_pdf_page_fit_height_note
                PdfPageFit.PAGE -> R.string.settings_pdf_page_fit_page_note
                PdfPageFit.FILL -> R.string.settings_pdf_page_fit_fill_note
            }
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderLayoutModeSettings(
    formatLabel: String,
    layoutMode: ReaderLayoutMode,
    testTagPrefix: String,
    asSettingsPanelLabel: Boolean = false,
    onLayoutModeChange: (ReaderLayoutMode) -> Unit
) {
    Text(
        stringResource(R.string.settings_format_layout, formatLabel),
        color = if (asSettingsPanelLabel) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Unspecified
        },
        style = if (asSettingsPanelLabel) {
            MaterialTheme.typography.titleSmall
        } else {
            MaterialTheme.typography.titleMedium
        }
    )
    val modes = ReaderLayoutMode.values()
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        modes.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = layoutMode == mode,
                onClick = { onLayoutModeChange(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                modifier = Modifier.testTag("$testTagPrefix-layout-${mode.name.lowercase()}")
            ) {
                Text(stringResource(mode.displayNameRes), maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderTapZoneSettings(
    value: LibraryReaderPreferences,
    onPreferencesChange: (LibraryReaderPreferences) -> Unit,
    testTagPrefix: String,
    asSettingsRows: Boolean = false
) {
    if (asSettingsRows) {
        SettingsDropdownRow(
            title = stringResource(R.string.settings_tap_zone_layout),
            selectedLabel = stringResource(value.tapZoneLayout.displayNameRes),
            testTag = "$testTagPrefix-layout-dropdown",
            options = ReaderTapZoneLayout.values().map {
                it to stringResource(it.displayNameRes)
            },
            optionTestTag = { layout ->
                "$testTagPrefix-layout-${layout.name.lowercase()}"
            },
            onSelected = { onPreferencesChange(value.copy(tapZoneLayout = it)) }
        )
        SettingsDropdownRow(
            title = stringResource(R.string.settings_tap_zone_inversion),
            selectedLabel = stringResource(value.tapZoneInvertMode.displayNameRes),
            testTag = "$testTagPrefix-invert-dropdown",
            options = ReaderTapZoneInvertMode.values().map {
                it to stringResource(it.displayNameRes)
            },
            optionTestTag = { invertMode ->
                "$testTagPrefix-invert-${invertMode.name.lowercase()}"
            },
            onSelected = { onPreferencesChange(value.copy(tapZoneInvertMode = it)) }
        )
        return
    }
    Text(
        stringResource(R.string.settings_tap_zone_layout),
        style = MaterialTheme.typography.titleMedium
    )
    ReaderChoiceDropdown(
        selectedLabel = stringResource(value.tapZoneLayout.displayNameRes),
        testTag = "$testTagPrefix-layout-dropdown",
        options = ReaderTapZoneLayout.values().map { it to stringResource(it.displayNameRes) },
        optionTestTag = { layout ->
            "$testTagPrefix-layout-${layout.name.lowercase()}"
        },
        onSelected = { onPreferencesChange(value.copy(tapZoneLayout = it)) }
    )
    Text(
        stringResource(R.string.settings_tap_zone_inversion),
        style = MaterialTheme.typography.titleMedium
    )
    ReaderChoiceDropdown(
        selectedLabel = stringResource(value.tapZoneInvertMode.displayNameRes),
        testTag = "$testTagPrefix-invert-dropdown",
        options = ReaderTapZoneInvertMode.values().map { it to stringResource(it.displayNameRes) },
        optionTestTag = { invertMode ->
            "$testTagPrefix-invert-${invertMode.name.lowercase()}"
        },
        onSelected = { onPreferencesChange(value.copy(tapZoneInvertMode = it)) }
    )
}

@Composable
private fun ReaderThemeDropdown(
    selected: EpubReaderTheme,
    presetSelected: Boolean,
    testTagPrefix: String,
    onSelected: (EpubReaderTheme) -> Unit,
    selectedLabelOverride: String? = null
) {
    ReaderChoiceDropdown(
        selectedLabel = if (presetSelected) {
            stringResource(selected.labelRes)
        } else {
            selectedLabelOverride ?: stringResource(selected.labelRes)
        },
        testTag = "$testTagPrefix-dropdown",
        options = EPUB_THEME_OPTIONS.map { it to stringResource(it.labelRes) },
        optionTestTag = { theme -> "$testTagPrefix-${theme.name.lowercase()}" },
        onSelected = onSelected
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderTextColorSettings(
    value: LibraryReaderPreferences,
    onPreferencesChange: (LibraryReaderPreferences) -> Unit,
    testTagPrefix: String,
    asSettingsRows: Boolean = false
) {
    var customTextColorDialogVisible by remember { mutableStateOf(false) }
    val systemDarkMode = isSystemInDarkTheme()
    val defaultTextColor = defaultReaderTextColor(
        customBackgroundActive = activeCustomReaderBackground(value) != null,
        presetTextColor = cssHexColorInt(value.backgroundTheme.foregroundCss),
        systemDarkMode = systemDarkMode
    )
    val textColorChips: @Composable () -> Unit = {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !value.useCustomTextColor,
                onClick = {
                    if (value.useCustomTextColor) {
                        onPreferencesChange(value.copy(useCustomTextColor = false))
                    }
                },
                label = { Text(stringResource(R.string.sheet_text_color_default)) },
                modifier = Modifier.testTag("$testTagPrefix-text-color-default")
            )
            FilterChip(
                selected = value.useCustomTextColor,
                onClick = {
                    when {
                        value.customTextColor == null ->
                            customTextColorDialogVisible = true
                        !value.useCustomTextColor ->
                            onPreferencesChange(value.copy(useCustomTextColor = true))
                    }
                },
                label = { Text(stringResource(R.string.sheet_text_color_custom)) },
                modifier = Modifier.testTag("$testTagPrefix-text-color-custom")
            )
        }
    }
    if (asSettingsRows) {
        SettingsPanel(title = stringResource(R.string.sheet_text_color)) {
            Text(
                stringResource(R.string.sheet_text_color_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            textColorChips()
        }
    } else {
        Text(
            stringResource(R.string.sheet_text_color),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            stringResource(R.string.sheet_text_color_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        textColorChips()
    }
    if (value.useCustomTextColor) {
        val selectedColor = value.customTextColor?.let(::customReaderBackgroundCss)
            ?: stringResource(R.string.sheet_text_color_default)
        if (asSettingsRows) {
            SettingsSelectionRow(
                title = stringResource(R.string.sheet_text_color_custom),
                value = selectedColor,
                summary = stringResource(R.string.sheet_text_color_custom_summary),
                modifier = Modifier.testTag("$testTagPrefix-text-color"),
                onClick = { customTextColorDialogVisible = true }
            )
        } else {
            AppPreferenceSelectionRow(
                title = stringResource(R.string.sheet_text_color_custom),
                value = selectedColor,
                summary = stringResource(R.string.sheet_text_color_custom_summary),
                testTag = "$testTagPrefix-text-color",
                onClick = { customTextColorDialogVisible = true }
            )
        }
    }
    if (customTextColorDialogVisible) {
        ReaderCustomTextColorDialog(
            initialColor = value.customTextColor ?: defaultTextColor,
            pageBackgroundColor = readerContentBackgroundColor(value),
            defaultTextColor = defaultTextColor,
            testTagPrefix = testTagPrefix,
            onApply = { color ->
                onPreferencesChange(
                    value.copy(
                        useCustomTextColor = true,
                        customTextColor = color
                    )
                )
                customTextColorDialogVisible = false
            },
            onReset = {
                onPreferencesChange(
                    value.copy(
                        useCustomTextColor = false,
                        customTextColor = null
                    )
                )
                customTextColorDialogVisible = false
            },
            onDismiss = { customTextColorDialogVisible = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderAppearanceSettings(
    value: LibraryReaderPreferences,
    onPreferencesChange: (LibraryReaderPreferences) -> Unit,
    testTagPrefix: String,
    showOptionsTheme: Boolean,
    showBackgroundTheme: Boolean,
    asSettingsRows: Boolean = false
) {
    var customBackgroundDialogVisible by remember { mutableStateOf(false) }

    if (showOptionsTheme) {
        if (asSettingsRows) {
            SettingsDropdownRow(
                title = stringResource(R.string.sheet_reader_theme_options),
                selectedLabel = stringResource(value.theme.labelRes),
                summary = stringResource(R.string.sheet_reader_theme_options_summary),
                testTag = "$testTagPrefix-theme-dropdown",
                options = EPUB_THEME_OPTIONS.map { it to stringResource(it.labelRes) },
                optionTestTag = { theme -> "$testTagPrefix-theme-${theme.name.lowercase()}" },
                onSelected = { theme -> onPreferencesChange(value.copy(theme = theme)) }
            )
        } else {
            Text(
                stringResource(R.string.sheet_reader_theme_options),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.sheet_reader_theme_options_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            ReaderThemeDropdown(
                selected = value.theme,
                presetSelected = true,
                testTagPrefix = "$testTagPrefix-theme",
                onSelected = { theme -> onPreferencesChange(value.copy(theme = theme)) }
            )
        }
    }

    if (showBackgroundTheme) {
        val selectCustomBackground: () -> Unit = {
            when {
                value.customBackgroundColor == null ->
                    customBackgroundDialogVisible = true
                else ->
                    onPreferencesChange(value.copy(useCustomBackground = true))
            }
        }
        if (asSettingsRows) {
            SettingsDropdownRow(
                title = stringResource(R.string.sheet_reading_background),
                selectedLabel = if (!value.useCustomBackground) {
                    stringResource(value.backgroundTheme.labelRes)
                } else {
                    stringResource(R.string.sheet_custom_background_custom)
                },
                summary = stringResource(R.string.sheet_reading_background_summary),
                testTag = "$testTagPrefix-background-theme-dropdown",
                options = EPUB_THEME_OPTIONS.map { it to stringResource(it.labelRes) },
                optionTestTag = { theme ->
                    "$testTagPrefix-background-theme-${theme.name.lowercase()}"
                },
                onSelected = { theme ->
                    onPreferencesChange(
                        value.copy(
                            backgroundTheme = theme,
                            useCustomBackground = false
                        )
                    )
                }
            )
            if (!value.useCustomBackground) {
                SettingsNavigationRow(
                    title = stringResource(R.string.sheet_custom_background_custom),
                    onClick = selectCustomBackground,
                    modifier = Modifier.testTag("$testTagPrefix-background-theme-custom")
                )
            }
        } else {
            Text(
                stringResource(R.string.sheet_reading_background),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.sheet_reading_background_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            ReaderThemeDropdown(
                selected = value.backgroundTheme,
                presetSelected = !value.useCustomBackground,
                testTagPrefix = "$testTagPrefix-background-theme",
                onSelected = { theme ->
                    onPreferencesChange(
                        value.copy(
                            backgroundTheme = theme,
                            useCustomBackground = false
                        )
                    )
                },
                selectedLabelOverride = stringResource(R.string.sheet_custom_background_custom)
            )
            if (!value.useCustomBackground) {
                TextButton(
                    onClick = selectCustomBackground,
                    modifier = Modifier.testTag("$testTagPrefix-background-theme-custom")
                ) {
                    Text(stringResource(R.string.sheet_custom_background_custom))
                }
            }
        }
        if (value.useCustomBackground) {
            val selectedColor = value.customBackgroundColor?.let(::customReaderBackgroundCss)
                ?: stringResource(R.string.sheet_custom_background_default)
            if (asSettingsRows) {
                SettingsSelectionRow(
                    title = stringResource(R.string.sheet_custom_background),
                    value = selectedColor,
                    summary = stringResource(R.string.sheet_custom_background_summary),
                    modifier = Modifier.testTag("$testTagPrefix-custom-background"),
                    onClick = { customBackgroundDialogVisible = true }
                )
            } else {
                AppPreferenceSelectionRow(
                    title = stringResource(R.string.sheet_custom_background),
                    value = selectedColor,
                    summary = stringResource(R.string.sheet_custom_background_summary),
                    testTag = "$testTagPrefix-custom-background",
                    onClick = { customBackgroundDialogVisible = true }
                )
            }
        }
        if (customBackgroundDialogVisible) {
            ReaderCustomBackgroundDialog(
                initialColor = value.customBackgroundColor ?: value.backgroundTheme.backgroundColor,
                testTagPrefix = testTagPrefix,
                onApply = { color ->
                    onPreferencesChange(
                        value.copy(
                            useCustomBackground = true,
                            customBackgroundColor = color
                        )
                    )
                    customBackgroundDialogVisible = false
                },
                onReset = {
                    onPreferencesChange(
                        value.copy(
                            useCustomBackground = false,
                            customBackgroundColor = null
                        )
                    )
                    customBackgroundDialogVisible = false
                },
                onDismiss = { customBackgroundDialogVisible = false }
            )
        }
    }
}

@Composable
private fun ReaderTextSizeControls(
    value: LibraryReaderPreferences,
    testTagPrefix: String,
    onPreferencesChange: (LibraryReaderPreferences) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = { onPreferencesChange(value.copy(fontScale = value.fontScale - 0.1f)) },
            modifier = Modifier.testTag("$testTagPrefix-font-decrease")
        ) { Text("A-") }
        Text(
            stringResource(R.string.settings_text_size, formatEpubFontScale(value.fontScale)),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedButton(
            onClick = { onPreferencesChange(value.copy(fontScale = value.fontScale + 0.1f)) },
            modifier = Modifier.testTag("$testTagPrefix-font-increase")
        ) { Text("A+") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReaderConfigurationControls(
    value: LibraryReaderPreferences,
    onPreferencesChange: (LibraryReaderPreferences) -> Unit,
    showTapZoneTutorialAfterChanges: Boolean = true,
    onShowTapZoneTutorialAfterChangesChange: (Boolean) -> Unit = {},
    testTagPrefix: String = "reader-options-reading",
    format: ReaderConfigurationFormat = ReaderConfigurationFormat.EPUB,
    onCustomFontRequest: () -> Unit = {},
    onCustomFontRemove: () -> Unit = {},
    onApplyToAllLibraries: (() -> Unit)? = null,
    initialSection: String? = null,
    showTypographyAndAppearanceSections: Boolean = true
) {
    CollapsibleReaderSettingsGroup(
        title = stringResource(R.string.settings_reader_group_navigation_and_tap_zones),
        testTag = "$testTagPrefix-section-navigation",
        initiallyExpanded = initialSection == "navigation",
        visible = initialSection == null || initialSection == "navigation"
    ) {
    AppPreferenceSwitchRow(
        title = stringResource(R.string.settings_volume_page_navigation),
        summary = stringResource(R.string.settings_volume_page_navigation_summary),
        checked = value.volumeButtonPageNavigation,
        testTag = "$testTagPrefix-volume-button-navigation",
        onCheckedChange = { enabled ->
            onPreferencesChange(value.copy(volumeButtonPageNavigation = enabled))
        }
    )
    AppPreferenceSwitchRow(
        title = stringResource(R.string.settings_swap_volume_buttons),
        summary = stringResource(R.string.settings_swap_volume_buttons_summary),
        checked = value.reverseVolumeButtonNavigation,
        enabled = value.volumeButtonPageNavigation,
        testTag = "$testTagPrefix-reverse-volume-button-navigation",
        onCheckedChange = { reversed ->
            onPreferencesChange(value.copy(reverseVolumeButtonNavigation = reversed))
        }
    )
    Text(
        stringResource(R.string.settings_reading_direction),
        style = MaterialTheme.typography.titleMedium
    )
    ReaderChoiceDropdown(
        selectedLabel = stringResource(value.readingDirection.displayNameRes),
        testTag = "$testTagPrefix-direction-dropdown",
        options = LibraryReadingDirection.values().map { it to stringResource(it.displayNameRes) },
        optionTestTag = { direction ->
            "$testTagPrefix-direction-${direction.name.lowercase()}"
        },
        onSelected = { onPreferencesChange(value.copy(readingDirection = it)) }
    )
    when (format) {
        ReaderConfigurationFormat.EPUB -> ReaderLayoutModeSettings(
            formatLabel = "EPUB",
            layoutMode = value.epubLayoutMode,
            testTagPrefix = "$testTagPrefix-epub",
            onLayoutModeChange = { onPreferencesChange(value.copy(epubLayoutMode = it)) }
        )
        ReaderConfigurationFormat.PDF -> ReaderLayoutModeSettings(
            formatLabel = "PDF",
            layoutMode = value.pdfLayoutMode,
            testTagPrefix = "$testTagPrefix-pdf",
            onLayoutModeChange = { onPreferencesChange(value.copy(pdfLayoutMode = it)) }
        )
        ReaderConfigurationFormat.COMIC -> ReaderLayoutModeSettings(
            formatLabel = "CBR/CBZ",
            layoutMode = value.comicLayoutMode,
            testTagPrefix = "$testTagPrefix-comic",
            onLayoutModeChange = { onPreferencesChange(value.copy(comicLayoutMode = it)) }
        )
    }
    val continuousLayoutMode = when (format) {
        ReaderConfigurationFormat.EPUB -> value.epubLayoutMode
        ReaderConfigurationFormat.PDF -> null
        ReaderConfigurationFormat.COMIC -> value.comicLayoutMode
    }
    if (continuousLayoutMode == ReaderLayoutMode.CONTINUOUS) {
        AppPreferenceSwitchRow(
            title = stringResource(R.string.settings_continuous_auto_navigation),
            summary = stringResource(R.string.settings_continuous_auto_navigation_summary),
            checked = value.continuousAutoNavigation,
            testTag = "$testTagPrefix-continuous-auto-navigation",
            onCheckedChange = { enabled ->
                onPreferencesChange(value.copy(continuousAutoNavigation = enabled))
            }
        )
    }
    ReaderTapZoneSettings(
        value = value,
        onPreferencesChange = onPreferencesChange,
        testTagPrefix = "$testTagPrefix-tap-zone"
    )
    AppPreferenceSwitchRow(
        title = stringResource(format.tapZoneTutorialPreferenceTitleRes()),
        summary = stringResource(R.string.settings_tap_zone_tutorial_summary),
        checked = showTapZoneTutorialAfterChanges,
        testTag = "$testTagPrefix-tap-zone-tutorial-after-changes",
        onCheckedChange = onShowTapZoneTutorialAfterChangesChange
    )
    }
    CollapsibleReaderSettingsGroup(
        title = stringResource(R.string.settings_reader_group_display),
        testTag = "$testTagPrefix-section-display",
        initiallyExpanded = initialSection == "display",
        visible = initialSection == null || initialSection == "display"
    ) {
    AppPreferenceSwitchRow(
        title = stringResource(R.string.settings_show_header),
        summary = stringResource(R.string.settings_show_header_summary),
        checked = value.showHeader,
        testTag = "$testTagPrefix-show-header",
        onCheckedChange = { enabled ->
            onPreferencesChange(value.copy(showHeader = enabled))
        }
    )
    if (format != ReaderConfigurationFormat.PDF) {
        AppPreferenceSwitchRow(
            title = stringResource(R.string.settings_show_page_progress),
            summary = stringResource(R.string.settings_show_page_progress_summary),
            checked = value.showPageProgress,
            testTag = "$testTagPrefix-show-page-progress",
            onCheckedChange = { enabled ->
                onPreferencesChange(value.copy(showPageProgress = enabled))
            }
        )
    }
    if (format != ReaderConfigurationFormat.COMIC) {
        AppPreferenceSwitchRow(
            title = stringResource(R.string.settings_show_time_and_battery),
            summary = stringResource(R.string.settings_show_time_and_battery_summary),
            checked = value.showTimeAndBattery,
            testTag = "$testTagPrefix-show-time-and-battery",
            onCheckedChange = { enabled ->
                onPreferencesChange(value.copy(showTimeAndBattery = enabled))
            }
        )
    }
    if (format == ReaderConfigurationFormat.EPUB) {
        AppPreferenceSwitchRow(
            title = stringResource(R.string.settings_show_chapter_title),
            summary = stringResource(R.string.settings_show_chapter_title_summary),
            checked = value.showChapterTitle,
            testTag = "$testTagPrefix-show-chapter-title",
            onCheckedChange = { enabled ->
                onPreferencesChange(value.copy(showChapterTitle = enabled))
            }
        )
        AppPreferenceSwitchRow(
            title = stringResource(R.string.settings_page_turn_animation),
            summary = stringResource(R.string.settings_page_turn_animation_summary),
            checked = value.pageTurnAnimationEnabled,
            testTag = "$testTagPrefix-page-turn-animation",
            onCheckedChange = { enabled ->
                onPreferencesChange(value.copy(pageTurnAnimationEnabled = enabled))
            }
        )
    }
    AppPreferenceSwitchRow(
        title = stringResource(R.string.settings_show_header_footer_borders),
        summary = stringResource(R.string.settings_show_header_footer_borders_summary),
        checked = value.showHeaderFooterBorders,
        testTag = "$testTagPrefix-show-header-footer-borders",
        onCheckedChange = { enabled ->
            onPreferencesChange(value.copy(showHeaderFooterBorders = enabled))
        }
    )
    if (format == ReaderConfigurationFormat.EPUB) {
        AppPreferenceSwitchRow(
            title = stringResource(R.string.settings_prefer_server_progress),
            summary = stringResource(R.string.settings_prefer_server_progress_summary),
            checked = value.preferServerProgressOnReopen,
            testTag = "$testTagPrefix-prefer-server-progress-on-reopen",
            onCheckedChange = { enabled ->
                onPreferencesChange(value.copy(preferServerProgressOnReopen = enabled))
            }
        )
    }
    }
    CollapsibleReaderSettingsGroup(
        title = stringResource(R.string.settings_reader_group_appearance),
        testTag = "$testTagPrefix-section-appearance",
        initiallyExpanded = initialSection == "appearance",
        visible = showTypographyAndAppearanceSections &&
            (initialSection == null || initialSection == "appearance"),
        headerVisible = initialSection != "appearance"
    ) {
    ReaderAppearanceSettings(
        value = value,
        onPreferencesChange = onPreferencesChange,
        testTagPrefix = testTagPrefix,
        showOptionsTheme = true,
        showBackgroundTheme = format == ReaderConfigurationFormat.EPUB
    )
    if (format == ReaderConfigurationFormat.EPUB) {
        ReaderTextColorSettings(
            value = value,
            onPreferencesChange = onPreferencesChange,
            testTagPrefix = testTagPrefix
        )
    }
    }
    if (format != ReaderConfigurationFormat.COMIC) {
        CollapsibleReaderSettingsGroup(
            title = stringResource(R.string.settings_reader_group_typography),
            testTag = "$testTagPrefix-section-typography",
            initiallyExpanded = initialSection == "typography",
            visible = showTypographyAndAppearanceSections &&
                (initialSection == null || initialSection == "typography"),
            headerVisible = initialSection != "typography"
        ) {
            ReaderTextSizeControls(value, testTagPrefix, onPreferencesChange)
            if (format == ReaderConfigurationFormat.EPUB) {
        var fontMenuExpanded by remember { mutableStateOf(false) }
        val customFontLabel = value.customFont
            ?.takeIf { value.fontFamily == EpubReaderFontFamily.CUSTOM }
            ?.displayName
        val selectedFontLabel = if (customFontLabel != null) {
            customFontLabel
        } else {
            stringResource(value.fontFamily.displayNameRes)
        }
        Text(
            stringResource(R.string.settings_fonts),
            style = MaterialTheme.typography.titleMedium
        )
        Box {
            OutlinedButton(
                onClick = { fontMenuExpanded = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("$testTagPrefix-font-family-dropdown")
            ) {
                Text(selectedFontLabel, modifier = Modifier.weight(1f))
                Text("▾")
            }
            DropdownMenu(
                expanded = fontMenuExpanded,
                onDismissRequest = { fontMenuExpanded = false }
            ) {
                Text(
                    stringResource(R.string.settings_normal_fonts),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                EPUB_NORMAL_FONT_FAMILY_OPTIONS.forEach { fontFamily ->
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(fontFamily.displayNameRes))
                        },
                        onClick = {
                            fontMenuExpanded = false
                            onPreferencesChange(value.copy(fontFamily = fontFamily))
                        },
                        modifier = Modifier.testTag(
                            "$testTagPrefix-font-family-${fontFamily.name.lowercase()}"
                        )
                    )
                }
                Text(
                    stringResource(R.string.settings_accessibility_fonts),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                EPUB_ACCESSIBILITY_FONT_FAMILY_OPTIONS.forEach { fontFamily ->
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(fontFamily.displayNameRes))
                        },
                        onClick = {
                            fontMenuExpanded = false
                            onPreferencesChange(value.copy(fontFamily = fontFamily))
                        },
                        modifier = Modifier.testTag(
                            "$testTagPrefix-font-family-${fontFamily.name.lowercase()}"
                        )
                    )
                }
                Text(
                    stringResource(R.string.settings_custom_font),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings_choose_custom_font)) },
                    onClick = {
                        fontMenuExpanded = false
                        onCustomFontRequest()
                    },
                    modifier = Modifier.testTag("$testTagPrefix-font-family-custom-choose")
                )
                if (value.customFont != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    R.string.settings_remove_custom_font,
                                    value.customFont.displayName
                                )
                            )
                        },
                        onClick = {
                            fontMenuExpanded = false
                            onCustomFontRemove()
                        },
                        modifier = Modifier.testTag("$testTagPrefix-font-family-custom-remove")
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(
                    R.string.settings_line_spacing,
                    formatEpubLineSpacing(value.lineSpacing)
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Slider(
                value = value.lineSpacing,
                onValueChange = { onPreferencesChange(value.copy(lineSpacing = it)) },
                valueRange = DEFAULT_EPUB_LINE_SPACING..MAX_EPUB_LINE_SPACING,
                steps = 9,
                modifier = Modifier.testTag("$testTagPrefix-line-spacing")
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(
                    R.string.settings_word_spacing,
                    formatEpubWordSpacing(value.wordSpacing)
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Slider(
                value = value.wordSpacing,
                onValueChange = { onPreferencesChange(value.copy(wordSpacing = it)) },
                valueRange = DEFAULT_EPUB_WORD_SPACING..MAX_EPUB_WORD_SPACING,
                steps = 9,
                modifier = Modifier.testTag("$testTagPrefix-word-spacing")
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(
                    R.string.settings_paragraph_spacing,
                    formatEpubParagraphSpacing(value.paragraphSpacing)
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Slider(
                value = value.paragraphSpacing,
                onValueChange = { onPreferencesChange(value.copy(paragraphSpacing = it)) },
                valueRange = DEFAULT_EPUB_PARAGRAPH_SPACING..MAX_EPUB_PARAGRAPH_SPACING,
                steps = 19,
                modifier = Modifier.testTag("$testTagPrefix-paragraph-spacing")
            )
        }
        EpubTypesettingSettings(value, testTagPrefix, onPreferencesChange)
        ReaderPageMarginsSettings(
            padding = value.padding,
            marginTapZoneExclusionPercent = value.marginTapZoneExclusionPercent,
            testTagPrefix = testTagPrefix,
            onPaddingChange = { onPreferencesChange(value.copy(padding = it)) },
            onMarginTapZoneExclusionChange = {
                onPreferencesChange(value.copy(marginTapZoneExclusionPercent = it))
            }
        )
        }
    }
    }
    if (format == ReaderConfigurationFormat.EPUB) {
        CollapsibleReaderSettingsGroup(
            title = stringResource(R.string.settings_reader_group_epub_options),
            testTag = "$testTagPrefix-section-epub",
            visible = initialSection == null
        ) {
            ReaderSpreadSettings(
                value = value,
                layoutMode = value.epubLayoutMode,
                testTagPrefix = "$testTagPrefix-epub",
                showComicOptions = false,
                onPreferencesChange = onPreferencesChange
            )
        }
    }
    if (format == ReaderConfigurationFormat.PDF) {
        CollapsibleReaderSettingsGroup(
            title = stringResource(R.string.settings_reader_group_typography),
            testTag = "$testTagPrefix-section-typography",
            initiallyExpanded = initialSection == "typography",
            visible = showTypographyAndAppearanceSections &&
                (initialSection == null || initialSection == "typography"),
            headerVisible = initialSection != "typography"
        ) {
            ReaderPageGapSettings(
                layoutMode = value.pdfLayoutMode,
                pageGapDp = value.pdfPageGapDp,
                testTagPrefix = "$testTagPrefix-pdf",
                onPageGapChange = { onPreferencesChange(value.copy(pdfPageGapDp = it)) }
            )
        }
        CollapsibleReaderSettingsGroup(
            title = stringResource(R.string.settings_reader_group_pdf_options),
            testTag = "$testTagPrefix-section-pdf",
            visible = initialSection == null
        ) {
            ReaderPdfPageFitSettings(
                pageFit = value.pdfPageFit,
                testTagPrefix = "$testTagPrefix-pdf",
                onPageFitChange = { onPreferencesChange(value.copy(pdfPageFit = it)) }
            )
            AppPreferenceSwitchRow(
                title = stringResource(R.string.settings_remove_page_gap),
                summary = stringResource(R.string.settings_remove_page_gap_summary),
                checked = value.joinPdfFacingPages,
                enabled = value.pdfLayoutMode == ReaderLayoutMode.PAGINATED,
                testTag = "$testTagPrefix-pdf-join-facing-pages",
                onCheckedChange = { onPreferencesChange(value.copy(joinPdfFacingPages = it)) }
            )
            AppPreferenceSwitchRow(
                title = stringResource(R.string.settings_invert_pdf_colors),
                summary = stringResource(R.string.settings_invert_pdf_colors_summary),
                checked = value.invertPdfColors,
                testTag = "$testTagPrefix-pdf-invert-colors",
                onCheckedChange = { onPreferencesChange(value.copy(invertPdfColors = it)) }
            )
        }
    }
    if (format == ReaderConfigurationFormat.COMIC) {
        CollapsibleReaderSettingsGroup(
            title = stringResource(R.string.settings_reader_group_typography),
            testTag = "$testTagPrefix-section-typography",
            initiallyExpanded = initialSection == "typography",
            visible = showTypographyAndAppearanceSections &&
                (initialSection == null || initialSection == "typography"),
            headerVisible = initialSection != "typography"
        ) {
            ReaderPageGapSettings(
                layoutMode = value.comicLayoutMode,
                pageGapDp = value.comicPageGapDp,
                testTagPrefix = "$testTagPrefix-comic",
                onPageGapChange = { onPreferencesChange(value.copy(comicPageGapDp = it)) }
            )
        }
        CollapsibleReaderSettingsGroup(
            title = stringResource(R.string.settings_reader_group_comic_options),
            testTag = "$testTagPrefix-section-comic",
            visible = initialSection == null
        ) {
            ReaderSpreadSettings(
                value = value,
                layoutMode = value.comicLayoutMode,
                testTagPrefix = "$testTagPrefix-comic",
                showComicOptions = true,
                onPreferencesChange = onPreferencesChange
            )
        }
    }
    onApplyToAllLibraries?.let { applyToAll ->
        var confirmVisible by remember { mutableStateOf(false) }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        Text(
            stringResource(R.string.sheet_apply_to_all_libraries),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            stringResource(R.string.sheet_apply_to_all_libraries_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedButton(
            onClick = { confirmVisible = true },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("$testTagPrefix-apply-to-all-libraries")
        ) {
            Text(stringResource(R.string.sheet_apply_to_all_libraries))
        }
        if (confirmVisible) {
            AlertDialog(
                onDismissRequest = { confirmVisible = false },
                title = {
                    Text(stringResource(R.string.sheet_apply_to_all_libraries_confirm_title))
                },
                text = {
                    Text(stringResource(R.string.sheet_apply_to_all_libraries_confirm_message))
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmVisible = false
                            applyToAll()
                        }
                    ) {
                        Text(stringResource(R.string.sheet_apply_to_all_libraries_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmVisible = false }) {
                        Text(stringResource(R.string.common_cancel))
                    }
                }
            )
        }
    }
}

@Composable
private fun ReaderSpreadSettings(
    value: LibraryReaderPreferences,
    layoutMode: ReaderLayoutMode,
    testTagPrefix: String,
    showComicOptions: Boolean,
    showTwoPageSpread: Boolean = true,
    onPreferencesChange: (LibraryReaderPreferences) -> Unit,
    asSettingsRows: Boolean = false
) {
    val spreadEnabled = value.twoPageSpread == ReaderSpreadMode.AUTO
    if (showTwoPageSpread) {
        val title = stringResource(R.string.settings_two_page_spread)
        val summary = stringResource(
            if (layoutMode == ReaderLayoutMode.PAGINATED) {
                R.string.settings_two_page_spread_summary_paginated
            } else {
                R.string.settings_two_page_spread_summary_other
            }
        )
        val onCheckedChange: (Boolean) -> Unit = { enabled ->
            onPreferencesChange(
                value.copy(
                    twoPageSpread = if (enabled) ReaderSpreadMode.AUTO else ReaderSpreadMode.OFF
                )
            )
        }
        if (asSettingsRows) {
            SettingsSwitchRow(
                title = title,
                description = summary,
                checked = spreadEnabled,
                modifier = Modifier.testTag("$testTagPrefix-two-page-spread"),
                onCheckedChange = onCheckedChange
            )
        } else {
            AppPreferenceSwitchRow(
                title = title,
                summary = summary,
                checked = spreadEnabled,
                testTag = "$testTagPrefix-two-page-spread",
                onCheckedChange = onCheckedChange
            )
        }
    }
    if (showComicOptions) {
        val coverAloneTitle = stringResource(R.string.settings_comic_spread_cover_alone)
        val coverAloneSummary = stringResource(R.string.settings_comic_spread_cover_alone_summary)
        val coverAloneChange: (Boolean) -> Unit = { enabled ->
            onPreferencesChange(value.copy(comicSpreadCoverAlone = enabled))
        }
        val shiftTitle = stringResource(R.string.settings_comic_spread_shift)
        val shiftSummary = stringResource(R.string.settings_comic_spread_shift_summary)
        val shiftChange: (Boolean) -> Unit = { enabled ->
            onPreferencesChange(value.copy(comicSpreadShift = enabled))
        }
        if (asSettingsRows) {
            SettingsSwitchRow(
                title = coverAloneTitle,
                description = coverAloneSummary,
                checked = value.comicSpreadCoverAlone,
                enabled = spreadEnabled,
                modifier = Modifier.testTag("$testTagPrefix-spread-cover-alone"),
                onCheckedChange = coverAloneChange
            )
            SettingsSwitchRow(
                title = shiftTitle,
                description = shiftSummary,
                checked = value.comicSpreadShift,
                enabled = spreadEnabled,
                modifier = Modifier.testTag("$testTagPrefix-spread-shift"),
                onCheckedChange = shiftChange
            )
        } else {
            AppPreferenceSwitchRow(
                title = coverAloneTitle,
                summary = coverAloneSummary,
                checked = value.comicSpreadCoverAlone,
                enabled = spreadEnabled,
                testTag = "$testTagPrefix-spread-cover-alone",
                onCheckedChange = coverAloneChange
            )
            AppPreferenceSwitchRow(
                title = shiftTitle,
                summary = shiftSummary,
                checked = value.comicSpreadShift,
                enabled = spreadEnabled,
                testTag = "$testTagPrefix-spread-shift",
                onCheckedChange = shiftChange
            )
        }
    }
}

@Composable
private fun ReaderColorWheel(
    hue: Float,
    saturation: Float,
    description: String,
    testTag: String,
    onColorSelected: (Float, Float) -> Unit
) {
    val wheelSize = remember { mutableStateOf(IntSize.Zero) }
    val currentOnColorSelected by rememberUpdatedState(onColorSelected)
    val hueColors = remember {
        listOf(
            Color.Red,
            Color.Yellow,
            Color.Green,
            Color.Cyan,
            Color.Blue,
            Color.Magenta,
            Color.Red
        )
    }
    val selectColorAt: (Offset) -> Unit = { position ->
        val width = wheelSize.value.width.toFloat()
        val height = wheelSize.value.height.toFloat()
        if (width > 0f && height > 0f) {
            val centerX = width / 2f
            val centerY = height / 2f
            val dx = position.x - centerX
            val dy = position.y - centerY
            val radius = minOf(width, height) / 2f
            val wheelSaturation = (sqrt(dx * dx + dy * dy) / radius).coerceIn(0f, 1f)
            val wheelHue = ((Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 360.0) % 360.0)
                .toFloat()
            currentOnColorSelected(wheelHue, wheelSaturation)
        }
    }

    Canvas(
        modifier = Modifier
            .size(308.dp)
            .onSizeChanged { wheelSize.value = it }
            .pointerInput(Unit) {
                detectTapGestures(onTap = selectColorAt)
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = selectColorAt,
                    onDrag = { change, _ ->
                        selectColorAt(change.position)
                        change.consume()
                    }
                )
            }
            .testTag(testTag)
            .semantics { contentDescription = description }
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f
        drawCircle(
            brush = Brush.sweepGradient(hueColors, center),
            radius = radius,
            center = center
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, Color.Transparent),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
        val angle = Math.toRadians(hue.toDouble())
        val indicatorCenter = Offset(
            center.x + cos(angle).toFloat() * radius * saturation,
            center.y + sin(angle).toFloat() * radius * saturation
        )
        drawCircle(Color.Black, radius = 8.8.dp.toPx(), center = indicatorCenter)
        drawCircle(Color.White, radius = 6.4.dp.toPx(), center = indicatorCenter)
        drawCircle(
            color = Color.Black,
            radius = 6.4.dp.toPx(),
            center = indicatorCenter,
            style = Stroke(width = 0.7.dp.toPx())
        )
    }
}

@Composable
private fun ReaderColorPickerDialog(
    title: String,
    initialColor: Int?,
    colorFieldTestTag: String,
    wheelTestTag: String,
    onApply: (Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    previewContent: @Composable (Int?) -> Unit
) {
    val startingColor = initialColor ?: 0xFFFFFFFF.toInt()
    val initialHsv = remember(initialColor) { readerColorToHsv(startingColor) }
    var hue by remember(initialColor) { mutableFloatStateOf(initialHsv.hue) }
    var saturation by remember(initialColor) { mutableFloatStateOf(initialHsv.saturation) }
    var brightness by remember(initialColor) { mutableFloatStateOf(initialHsv.brightness) }
    var hexValue by remember(initialColor) {
        mutableStateOf(customReaderBackgroundHex(startingColor))
    }
    val color = parseCustomReaderHex(hexValue)
    val invalidValue = hexValue.isNotEmpty() && color == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    ReaderColorWheel(
                        hue = hue,
                        saturation = saturation,
                        description = stringResource(R.string.sheet_custom_background_wheel_description),
                        testTag = wheelTestTag,
                        onColorSelected = { selectedHue, selectedSaturation ->
                            hue = selectedHue
                            saturation = selectedSaturation
                            val selected = readerColorFromHsv(hue, saturation, brightness)
                            hexValue = customReaderBackgroundHex(selected)
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        stringResource(R.string.sheet_custom_background_brightness),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = brightness,
                        onValueChange = { selectedBrightness ->
                            brightness = selectedBrightness
                            val selected = readerColorFromHsv(hue, saturation, brightness)
                            hexValue = customReaderBackgroundHex(selected)
                        },
                        valueRange = 0f..1f,
                        steps = 99,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("$wheelTestTag-brightness")
                    )
                    Text("${(brightness * 100).roundToInt()}%")
                }
                OutlinedTextField(
                    value = hexValue,
                    onValueChange = { entered ->
                        val normalized = entered
                            .trim()
                            .removePrefix("#")
                            .filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
                            .take(6)
                            .uppercase()
                        hexValue = normalized
                        parseCustomReaderHex(normalized)?.let { enteredColor ->
                            val hsv = readerColorToHsv(enteredColor)
                            hue = hsv.hue
                            saturation = hsv.saturation
                            brightness = hsv.brightness
                        }
                    },
                    label = { Text(stringResource(R.string.sheet_custom_background_hex)) },
                    prefix = { Text("#") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(colorFieldTestTag),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                )
                Text(
                    stringResource(R.string.sheet_custom_background_preview),
                    style = MaterialTheme.typography.titleSmall
                )
                previewContent(color)
                if (invalidValue) {
                    Text(
                        stringResource(R.string.sheet_custom_background_invalid),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { color?.let(onApply) },
                enabled = color != null
            ) {
                Text(stringResource(R.string.sheet_custom_background_apply))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) {
                    Text(stringResource(R.string.sheet_custom_background_reset))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        }
    )
}

@Composable
private fun ReaderCustomBackgroundDialog(
    initialColor: Int?,
    testTagPrefix: String,
    onApply: (Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    ReaderColorPickerDialog(
        title = stringResource(R.string.sheet_custom_background_dialog_title),
        initialColor = initialColor,
        colorFieldTestTag = "$testTagPrefix-custom-background-hex",
        wheelTestTag = "$testTagPrefix-custom-background-wheel",
        onApply = onApply,
        onReset = onReset,
        onDismiss = onDismiss,
        previewContent = { color ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(color?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                color?.let {
                    Text(
                        text = customReaderBackgroundCss(it),
                        color = Color(customReaderBackgroundTextColor(it)),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    )
}

@Composable
private fun ReaderCustomTextColorDialog(
    initialColor: Int?,
    pageBackgroundColor: Int,
    defaultTextColor: Int,
    testTagPrefix: String,
    onApply: (Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    ReaderColorPickerDialog(
        title = stringResource(R.string.sheet_text_color_dialog_title),
        initialColor = initialColor,
        colorFieldTestTag = "$testTagPrefix-text-color-hex",
        wheelTestTag = "$testTagPrefix-text-color-wheel",
        onApply = onApply,
        onReset = onReset,
        onDismiss = onDismiss,
        previewContent = { color ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(pageBackgroundColor)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.sheet_text_color_sample),
                    color = Color(color ?: defaultTextColor),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    )
}

@Composable
private fun AppPreferenceSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    testTag: String,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        trailingContent = {
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = null
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun AppPreferenceSelectionRow(
    title: String,
    value: String,
    testTag: String,
    summary: String? = null,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = {
            Column {
                Text(value, color = MaterialTheme.colorScheme.primary)
                summary?.let { Text(it) }
            }
        },
        trailingContent = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(onClick = onClick)
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun <T> AppPreferenceChoiceDialog(
    title: String,
    choices: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                choices.forEach { choice ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(choice) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RadioButton(
                            selected = choice == selected,
                            onClick = { onSelect(choice) }
                        )
                        Text(label(choice), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

@Composable
private fun AboutScreen(
    state: BrowserState,
    modifier: Modifier,
    releaseCheckStatus: ReleaseCheckStatus,
    onCheckForUpdates: () -> Unit
) {
    val context = LocalContext.current
    val openLink: (String) -> Unit = { url ->
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("about-screen"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OrbitEyebrow(stringResource(R.string.settings_about_eyebrow))
                Text(
                    stringResource(R.string.settings_about_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    stringResource(R.string.settings_about_intro),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(stringResource(R.string.settings_about_description))
            }
        }
        item {
            HorizontalDivider()
            Column(
                modifier = Modifier.padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    stringResource(R.string.settings_about_build_info),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    stringResource(
                        R.string.settings_about_version,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE
                    )
                )
                Text(
                    stringResource(R.string.settings_about_connected_server),
                    style = MaterialTheme.typography.labelMedium
                )
                Text(state.serverUrl, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.settings_about_updates),
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedButton(
                    onClick = onCheckForUpdates,
                    enabled = releaseCheckStatus != ReleaseCheckStatus.CHECKING,
                    modifier = Modifier.testTag("check-for-updates")
                ) {
                    if (releaseCheckStatus == ReleaseCheckStatus.CHECKING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(stringResource(R.string.settings_about_check_updates))
                }
                val updateStatusRes = when (releaseCheckStatus) {
                    ReleaseCheckStatus.UP_TO_DATE -> R.string.settings_about_up_to_date
                    ReleaseCheckStatus.UPDATE_AVAILABLE ->
                        R.string.settings_about_update_available
                    ReleaseCheckStatus.ERROR -> R.string.settings_about_update_error
                    else -> null
                }
                updateStatusRes?.let {
                    Text(
                        stringResource(it),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        stringResource(R.string.settings_about_not_official),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(stringResource(R.string.settings_about_not_official_body))
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.settings_about_acknowledgements),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(stringResource(R.string.settings_about_acknowledgements_body))
                Text(stringResource(R.string.settings_about_acknowledgements_libraries))
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.settings_about_project_links),
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = { openLink("https://github.com/van-geaux/lagrange-reader") }) {
                    Text(stringResource(R.string.settings_about_link_github))
                }
                TextButton(onClick = { openLink("https://github.com/BookOrbit") }) {
                    Text(stringResource(R.string.settings_about_link_bookorbit))
                }
                TextButton(onClick = { openLink("https://readium.org/") }) {
                    Text(stringResource(R.string.settings_about_link_readium))
                }
                TextButton(onClick = { openLink("https://github.com/van-geaux/lagrange-reader/blob/main/LICENSE") }) {
                    Text(stringResource(R.string.settings_about_link_license))
                }
                TextButton(onClick = { openLink("https://github.com/van-geaux/lagrange-reader/blob/main/THIRD_PARTY_NOTICES.md") }) {
                    Text(stringResource(R.string.settings_about_link_notices))
                }
            }
        }
    }
}

@Composable
private fun CatalogImage(
    url: String?,
    label: String,
    loader: suspend (String) -> ByteArray?,
    modifier: Modifier
) {
    val cacheKey = url?.let(::catalogImageCacheKey)
    val bitmap by produceState<Bitmap?>(initialValue = cacheKey?.let(coverBitmapCache::get), url) {
        value = url?.let { imageUrl -> loadCatalogBitmap(imageUrl, loader) }
    }
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = label,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(label.substringAfterLast(" ").take(1).uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SeriesCatalogCover(
    url: String?,
    label: String,
    loader: suspend (String) -> ByteArray?,
    aspectRatio: CoverAspectRatio
) {
    Box(
        modifier = Modifier.fillMaxWidth().aspectRatio(BOOK_CARD_COVER_SLOT_ASPECT_RATIO),
        contentAlignment = BOOK_CARD_COVER_ALIGNMENT
    ) {
        CatalogImage(
            url = url,
            label = label,
            loader = loader,
            modifier = Modifier.fillMaxWidth().aspectRatio(aspectRatio.widthToHeight)
                .testTag("series-cover-$label")
        )
    }
}

internal fun catalogImageCacheKey(url: String): String = url

private suspend fun loadCatalogBitmap(
    url: String,
    loader: suspend (String) -> ByteArray?
): Bitmap? {
    val key = catalogImageCacheKey(url)
    coverBitmapCache.get(key)?.let { return it }
    val lock = coverLoadLocks[(key.hashCode() and Int.MAX_VALUE) % coverLoadLocks.size]
    return lock.withLock {
        coverBitmapCache.get(key)?.let { return@withLock it }
        val bytes = loadCatalogImageWithRetry(url, loader) ?: return@withLock null
        val bitmap = try {
            withContext(Dispatchers.Default) {
                decodeCoverBitmap(bytes, targetWidth = 256, targetHeight = 384)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            null
        }
        bitmap?.also {
            coverBitmapCache.put(key, bitmap)
        }
    }
}

/**
 * The downloaded books behind the library screen's local-books shelf and the Downloads screen,
 * kept from the last load. Loading reads every download record, which checks each copy on a
 * removable card, and the whole saved catalogue. It ran on every return to those screens, and the
 * books appeared late. They now start from the last result and reload only when local copies
 * changed, the result is older than [maxAgeMillis] or a manual refresh asks: downloads finished
 * by the background worker do not tell the screens. A confirmed empty result is retained as
 * known empty, while a failed read returns null and leaves the previous shelf in place.
 */
internal class LocalBooksShelfCache(
    private val maxAgeMillis: Long = 60_000L,
    private val clock: () -> Long = { android.os.SystemClock.elapsedRealtime() }
) {
    private class Entry(val key: LocalBooksShelfKey, val books: List<BookSummary>, val loadedAtMillis: Long)

    @Volatile
    private var entry: Entry? = null

    /**
     * The last shelf loaded for this account, even from an older revision of its local copies.
     * A screen shows it until the reload lands, so the shelf doesn't vanish when local copies
     * changed while the screen was closed. It leaves out the books whose copy the app removed
     * after the shelf loaded, going by [BrowserState.localCopyRemovedAtRevision], so a deleted
     * book doesn't show again first.
     */
    fun cached(
        key: LocalBooksShelfKey,
        localCopyRemovedAtRevision: Map<String, Int> = emptyMap()
    ): List<BookSummary>? {
        val last = entry?.takeIf { it.key.account == key.account } ?: return null
        val loadedAt = last.key.revision
        fun removedSince(book: BookSummary): Boolean =
            (book.fileId?.let(localCopyRemovedAtRevision::get) ?: return false) > loadedAt
        return if (last.books.none(::removedSince)) last.books else last.books.filterNot(::removedSince)
    }

    /** The last shelf, only when it was loaded for this revision and isn't too old to trust. */
    fun fresh(key: LocalBooksShelfKey): List<BookSummary>? =
        entry?.takeIf { it.key == key && clock() - it.loadedAtMillis < maxAgeMillis }?.books

    /** Forgets the last shelf, so tests that share an account key don't see each other's books. */
    fun clear() {
        entry = null
    }

    /** Keeps a payload only after a loader has confirmed that it completed successfully. */
    fun store(key: LocalBooksShelfKey, books: List<BookSummary>) {
        entry = Entry(key, books, clock())
    }

    /**
     * Loads a result that distinguishes success from failure, including a confirmed empty shelf.
     * The [fresh] shelf is reused unless [reload] asks to read local copies again, as a manual
     * refresh does. Null means that the read failed and no cache entry should replace what is
     * already shown.
     */
    suspend fun load(
        key: LocalBooksShelfKey,
        reload: Boolean = false,
        loader: suspend () -> List<BookSummary>?
    ): List<BookSummary>? {
        if (!reload) fresh(key)?.let { return it }
        val books = try {
            loader()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            null
        } ?: return null
        store(key, books)
        return books
    }
}

/**
 * One screen's loads of the local-books shelf through [cache]. With [reloadOnEntry] the first
 * load reads local copies again even when the cached shelf is fresh, and a new reload key, a
 * manual refresh, always does. Other loads take a fresh cached shelf.
 */
internal class LocalBooksShelfLoads(
    private val cache: LocalBooksShelfCache,
    reloadOnEntry: Boolean,
    reloadKey: Int
) {
    private var loadedReloadKey: Int? = reloadKey.takeUnless { reloadOnEntry }

    suspend fun load(
        key: LocalBooksShelfKey,
        reloadKey: Int,
        loader: suspend () -> List<BookSummary>?
    ): List<BookSummary>? {
        val books = cache.load(key, reload = reloadKey != loadedReloadKey, loader)
        loadedReloadKey = reloadKey
        return books
    }
}

internal val localBooksShelfCache = LocalBooksShelfCache()

/**
 * Runs [remove], a removal of local copies that doesn't go through the coordinator, so the
 * local-books revision stays put. Forgets the last shelf before and after, even when leaving
 * Settings cancels the removal part way, so neither screen shows removed books when it opens.
 */
internal suspend fun <T> forgettingLocalBooksShelf(
    cache: LocalBooksShelfCache = localBooksShelfCache,
    remove: suspend () -> T
): T {
    cache.clear()
    try {
        return remove()
    } finally {
        cache.clear()
    }
}

/** Which account a local-books shelf belongs to, and which revision of its local copies. */
internal data class LocalBooksShelfKey(val account: Any, val revision: Int)

/**
 * Downloads are stored per account, and a profile keeps its server URL and ID when another
 * account signs in to it, so the session generation keeps one account's shelf from showing for
 * the next.
 */
internal fun localBooksShelfKey(state: BrowserState): LocalBooksShelfKey =
    LocalBooksShelfKey(
        account = listOf(state.serverUrl, state.profileId, state.sessionGeneration),
        revision = state.localBooksRevision
    )

private data class LocalBooksShelfUiState(
    val books: List<BookSummary>?,
    val isLoading: Boolean
)

@Composable
private fun rememberLocalBooksShelf(
    state: BrowserState,
    loader: suspend () -> List<BookSummary>?,
    reloadOnEntry: Boolean = false,
    reloadKey: Int = 0,
    onLoadFinished: (reloadKey: Int) -> Unit = {}
): LocalBooksShelfUiState {
    val shelfKey = localBooksShelfKey(state)
    val localCopyRemovedAtRevision = state.localCopyRemovedAtRevision
    // The shelf key the screen wants now. It only changes through recomposition, which happens
    // before the load it replaces is cancelled, so a load cancelled for a newer revision or
    // account doesn't report finishing while the newer one runs. The current load always
    // reports, even when it fails, with its reload key: the screen changes that key itself, so
    // it compares the key with its own live state rather than a recomposition behind.
    val currentShelfKey by rememberUpdatedState(shelfKey)
    // A new revision keeps showing the last shelf until the reload lands, so it doesn't blink
    // empty, both on an open screen (produceState keeps its value when its key changes) and on
    // one opened afterwards (the cache hands back the account's last shelf, less the books
    // deleted in the app since). A new account starts over from its own cache instead of the
    // last account's shelf. See LocalBooksShelfLoads for reloadOnEntry and reloadKey. A reload
    // that finds nothing changed returns an equal list, which produceState doesn't redraw.
    return key(shelfKey.account) {
        val loads = remember { LocalBooksShelfLoads(localBooksShelfCache, reloadOnEntry, reloadKey) }
        val startingShelf = remember { localBooksShelfCache.cached(shelfKey, localCopyRemovedAtRevision) }
        produceState(
            initialValue = LocalBooksShelfUiState(
                books = startingShelf,
                isLoading = startingShelf == null
            ),
            shelfKey,
            reloadKey
        ) {
            try {
                val loaded = UiCacheForegroundLoads.run {
                    loads.load(shelfKey, reloadKey, loader)
                }
                value = if (loaded != null) {
                    LocalBooksShelfUiState(books = loaded, isLoading = false)
                } else {
                    value.copy(isLoading = false)
                }
            } finally {
                if (currentShelfKey == shelfKey) onLoadFinished(reloadKey)
            }
        }.value
    }
}

private const val NOW_READING_PREVIEW_LIMIT = 3 // Featured book plus two in-progress rows.

private fun LazyListScope.nowReadingItems(
    books: List<BookSummary>,
    isLoadingLocalBooks: Boolean,
    canEditReadingStatus: Boolean,
    state: BrowserState,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onContinueBook: (BookSummary) -> Unit,
    onOpenLibrary: () -> Unit,
    onSeeAll: () -> Unit,
    onDownload: ((BookSummary) -> Unit)?,
    onCancelDownload: ((BookSummary) -> Unit)?,
    onClearFailedDownload: ((BookSummary) -> Unit)?,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    onRemoveFromCurrentlyReading: (BookSummary) -> Unit
) {
    item(key = "now-reading-title") {
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.browse_reading_kicker),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.browse_now_reading),
                style = MaterialTheme.typography.displayMedium.copy(fontFamily = FontFamily.Serif),
                modifier = Modifier.semantics { heading() })
        }
    }
    if (books.isEmpty()) {
        item(key = "now-reading-empty") {
            if (state.isLoadingBooks || state.isRefreshing || isLoadingLocalBooks) {
                LoadingFeedRow(stringResource(R.string.browse_loading_books))
            } else {
                Surface(modifier = Modifier.padding(horizontal = 20.dp), shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.browse_now_reading_empty),
                            style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.browse_now_reading_empty_help),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = onOpenLibrary) { Text(stringResource(R.string.browse_library)) }
                    }
                }
            }
        }
    }
    items(books.take(NOW_READING_PREVIEW_LIMIT), key = { "now-reading:${it.libraryId}:${it.id}" }) { book ->
        Column(Modifier.padding(horizontal = 20.dp)) {
            val isLead = book == books.first()
            if (!isLead && book == books.getOrNull(1)) {
                Text(stringResource(R.string.browse_also_in_progress),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 10.dp, bottom = 8.dp).semantics { heading() })
            }
            ShelfBookCard(
                book = book, coverLoader = coverLoader, onClick = { onBookSelected(book) },
                downloadState = state.cardDownloadState(book), progressRow = true, leadProgress = isLead, readingHero = isLead,
                onDownload = onDownload?.let { action -> { action(book) } }, onCancelDownload = onCancelDownload?.let { action -> { action(book) } },
                onClearFailedDownload = onClearFailedDownload?.let { action -> { action(book) } }, onDeleteLocalCopy = { onDeleteLocalCopy(book) },
                onMarkAsRead = if (state.isOfflineSnapshot || !canEditReadingStatus) null else { { onMarkAsRead(book) } },
                onMarkAsUnread = if (state.isOfflineSnapshot || !canEditReadingStatus) null else { { onMarkAsUnread(book) } },
                onMarkAsStatus = onMarkAsStatus.takeUnless { state.isOfflineSnapshot || !canEditReadingStatus },
                onRemoveFromCurrentlyReading = if (state.isOfflineSnapshot || !canEditReadingStatus) null else { { onRemoveFromCurrentlyReading(book) } },
                onContinue = if (isLead) { { onContinueBook(book) } } else null
            )
        }
    }
    if (books.size > NOW_READING_PREVIEW_LIMIT) item(key = "now-reading-see-all") {
        TextButton(onClick = onSeeAll, modifier = Modifier.padding(horizontal = 12.dp)) { Text(stringResource(R.string.browse_see_all)) }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun ReadingHomeScreen(
    state: BrowserState,
    listState: LazyListState,
    modifier: Modifier,
    onRefresh: () -> Unit,
    cachedCoverLoader: suspend (BookSummary) -> ByteArray?,
    artworkBooksLoader: suspend (String, Boolean) -> List<BookSummary>,
    artworkCoverLoader: suspend (BookSummary) -> ByteArray?,
    bannerCache: HomeBannerCache,
    onSeeAllLibraries: () -> Unit,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    localBooksLoader: suspend () -> List<BookSummary>? = { null },
    usesLocalBooksAsHome: Boolean = false,
    canEditReadingStatus: Boolean = true,
    onOpenLibrary: () -> Unit,
    onLibraryTileSelected: (String) -> Unit,
    onBookSelected: (BookSummary) -> Unit,
    onContinueBook: (BookSummary) -> Unit,
    localOnDeckEnabled: Boolean,
    onHomeSectionSelected: (HomeSection) -> Unit,
    onSeriesSelected: ((String) -> Unit)?,
    onDownload: (BookSummary) -> Unit,
    onCancelDownload: (BookSummary) -> Unit,
    onClearFailedDownload: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    onRemoveFromCurrentlyReading: (BookSummary) -> Unit
) {
    val localBooksShelf = if (usesLocalBooksAsHome) {
        rememberLocalBooksShelf(state, localBooksLoader)
    } else {
        null
    }
    val downloadedLocalBooks = localBooksShelf?.books.orEmpty()
    val readingBooks = remember(
        state.homeShelves,
        state.homeBooks,
        downloadedLocalBooks,
        usesLocalBooksAsHome
    ) {
        homeCurrentlyReadingBooks(
            books = state.homeBooks,
            providerShelves = state.homeShelves,
            downloadedLocalBooks = downloadedLocalBooks,
            usesLocalBooksAsHome = usesLocalBooksAsHome
        ).distinctBy { it.libraryId to it.id }
    }
    var artworkRound by remember { mutableIntStateOf(0) }
    val artworkSession = remember(state.serverUrl, state.profileId, artworkRound, state.isOfflineSnapshot) {
        HomeLibraryArtworkSession()
    }
    PullToRefreshLayout(
        isRefreshing = state.isRefreshing,
        onRefresh = {
            artworkRound++
            onRefresh()
        },
        modifier = modifier.fillMaxSize().testTag("home_pull_to_refresh")
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().testTag("home-feed"),
            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            nowReadingItems(
                books = readingBooks,
                isLoadingLocalBooks = localBooksShelf?.isLoading == true,
                canEditReadingStatus = canEditReadingStatus,
                state = state,
                coverLoader = coverLoader,
                onBookSelected = onBookSelected,
                onContinueBook = onContinueBook,
                onOpenLibrary = onOpenLibrary,
                onSeeAll = { onHomeSectionSelected(HomeSection.CURRENTLY_READING) },
                onDownload = onDownload,
                onCancelDownload = onCancelDownload,
                onClearFailedDownload = onClearFailedDownload,
                onDeleteLocalCopy = onDeleteLocalCopy,
                onMarkAsRead = onMarkAsRead,
                onMarkAsUnread = onMarkAsUnread,
                onMarkAsStatus = onMarkAsStatus,
                onRemoveFromCurrentlyReading = onRemoveFromCurrentlyReading
            )
            if (state.libraries.isNotEmpty()) {
                item(key = "my-libraries") {
                    HomeLibraryShelf(
                        state = state,
                        cachedCoverLoader = cachedCoverLoader,
                        onSelect = onLibraryTileSelected,
                        artworkBooksLoader = artworkBooksLoader,
                        artworkCoverLoader = artworkCoverLoader,
                        bannerCache = bannerCache,
                        allowWarmNetwork = artworkRound > 0,
                        isHomeScrolling = { listState.isScrollInProgress },
                        onSeeAll = onSeeAllLibraries,
                        artworkSession = artworkSession
                    )
                }
            }
            for (section in listOf(HomeSection.ON_DECK, HomeSection.WANT_TO_READ)) {
                val series = if (section == HomeSection.ON_DECK) {
                    aggregateHomeReadingShelf(state, section, localOnDeckEnabled, series = true)
                } else emptyList()
                val books = aggregateHomeReadingShelf(state, section, localOnDeckEnabled)
                if (series.isNotEmpty() || books.isNotEmpty()) item(key = "aggregate-${section.name}") {
                    val title = stringResource(section.titleRes)
                    if (series.isNotEmpty()) {
                        SeriesShelf(title, series.take(HOME_PREVIEW_LIMIT).map { (it.seriesName ?: it.title) to it },
                            coverLoader, onSeriesSelected, onSeeAll = { onHomeSectionSelected(section) })
                    } else {
                        BookShelf(
                            title = title,
                            books = books.take(HOME_PREVIEW_LIMIT),
                            coverLoader = coverLoader,
                            onBookSelected = onBookSelected,
                            state = state,
                            onDownload = onDownload,
                            onCancelDownload = onCancelDownload,
                            onClearFailedDownload = onClearFailedDownload,
                            onDeleteLocalCopy = onDeleteLocalCopy,
                            onMarkAsRead = onMarkAsRead.takeUnless { state.isOfflineSnapshot },
                            onMarkAsUnread = onMarkAsUnread.takeUnless { state.isOfflineSnapshot },
                            onMarkAsStatus = onMarkAsStatus.takeUnless { state.isOfflineSnapshot },
                            onSeeAll = { onHomeSectionSelected(section) }
                        )
                    }
                }
            }
        }
    }
}

internal fun homeLibraryArtworkCandidates(
    libraryId: String,
    homeBooks: List<BookSummary>,
    catalog: List<BookSummary>,
    limit: Int = 4
): List<BookSummary> = (homeBooks.asSequence() + catalog.asSequence())
    .filter { it.libraryId == libraryId && !it.isServerMissing }
    .distinctBy { it.id }
    .take(limit)
    .toList()

internal fun homeLibraryArtworkOrder(
    books: List<BookSummary>,
    previousId: String?,
    random: kotlin.random.Random = kotlin.random.Random.Default
): List<BookSummary> {
    val (alternatives, previous) = books.shuffled(random).partition { it.id != previousId }
    return alternatives + previous
}

private const val HOME_LIBRARY_PREVIEW_LIMIT = 4
internal fun homeLibraryPreview(libraries: List<LibrarySummary>): List<LibrarySummary> =
    libraries.take(HOME_LIBRARY_PREVIEW_LIMIT)

internal class HomeBannerCache {
    private val recent = LruCache<String, List<Pair<String, Bitmap>>>(HOME_LIBRARY_PREVIEW_LIMIT)
    val networkPermit = Semaphore(1)

    fun displayed(libraryId: String): Pair<String, Bitmap>? = recent.get(libraryId)?.firstOrNull()
    fun alternative(libraryId: String, previousId: String?): Pair<String, Bitmap>? =
        recent.get(libraryId)?.filter { it.first != previousId }?.randomOrNull()

    fun remember(libraryId: String, artwork: Pair<String, Bitmap>) {
        recent.put(libraryId, (listOf(artwork) + recent.get(libraryId).orEmpty()
            .filterNot { it.first == artwork.first }).take(3))
    }
}

internal fun homeLibraryArtworkUsesPlaceholder(reduceMotion: Boolean, colorEink: Boolean): Boolean =
    reduceMotion || colorEink

internal class HomeLibraryArtworkSession {
    val covers = mutableStateMapOf<String, Bitmap?>()
}

private suspend fun resolveHomeLibraryArtwork(
    libraryId: String,
    state: BrowserState,
    cache: HomeBannerCache,
    allowWarmNetwork: Boolean,
    isScrolling: () -> Boolean,
    cachedCoverLoader: suspend (BookSummary) -> ByteArray?,
    booksLoader: suspend (String, Boolean) -> List<BookSummary>,
    coverLoader: suspend (BookSummary) -> ByteArray?
): Pair<String, Bitmap>? {
    val previous = cache.displayed(libraryId)
    cache.alternative(libraryId, previous?.first)?.let { return it }
    val known = homeLibraryArtworkCandidates(libraryId, state.homeBooks, state.books, limit = 24)
    val checked = mutableSetOf<String>()
    suspend fun decode(bytes: ByteArray?): Bitmap? = bytes?.let {
        withContext(Dispatchers.Default) { decodeCoverBitmap(it, 480, 480) }
    }
    suspend fun cached(books: List<BookSummary>): Pair<String, Bitmap>? {
        for (book in homeLibraryArtworkOrder(books, previous?.first)) {
            if (book.id == previous?.first || book.id in checked || checked.size >= 4) continue
            checked += book.id
            decode(cachedCoverLoader(book))?.let { return book.id to it }
        }
        return null
    }
    cached(known)?.let { return it }
    if (previous != null && !allowWarmNetwork) return previous
    val local = if (known.size < 4) booksLoader(libraryId, false) else emptyList()
    val candidates = homeLibraryArtworkCandidates(libraryId, known, local, limit = 24)
    cached(candidates)?.let { return it }
    if (state.isOfflineSnapshot) return previous
    return cache.networkPermit.withPermit {
        do {
            snapshotFlow { isScrolling() }.first { !it }
            delay(180)
        } while (isScrolling())
        withTimeoutOrNull(4_000) {
            val pool = if (candidates.size < 4) {
                homeLibraryArtworkCandidates(libraryId, candidates, booksLoader(libraryId, true), limit = 24)
            } else candidates
            cached(pool)?.let { return@withTimeoutOrNull it }
            val book = homeLibraryArtworkOrder(pool, previous?.first)
                .firstOrNull { it.id != previous?.first } ?: return@withTimeoutOrNull null
            if (isScrolling()) return@withTimeoutOrNull null
            decode(coverLoader(book))?.let { book.id to it }
        } ?: previous
    }
}

@Composable
internal fun HomeLibraryShelf(
    state: BrowserState,
    cachedCoverLoader: suspend (BookSummary) -> ByteArray?,
    onSelect: (String) -> Unit,
    artworkBooksLoader: suspend (String, Boolean) -> List<BookSummary> = { _, _ -> emptyList() },
    artworkCoverLoader: suspend (BookSummary) -> ByteArray? = { null },
    bannerCache: HomeBannerCache = remember(state.serverUrl, state.profileId) { HomeBannerCache() },
    allowWarmNetwork: Boolean = false,
    isHomeScrolling: () -> Boolean = { false },
    onSeeAll: (() -> Unit)? = null,
    artworkSession: HomeLibraryArtworkSession = remember(state.serverUrl, state.profileId, state.isOfflineSnapshot) {
        HomeLibraryArtworkSession()
    }
) {
    val usePlaceholderArtwork = homeLibraryArtworkUsesPlaceholder(
        reduceMotion = LocalReduceMotion.current,
        colorEink = LocalColorEinkTheme.current
    )
    val preview = homeLibraryPreview(state.libraries)
    val rowState = rememberLazyListState()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.browse_my_libraries), Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge)
            if (state.libraries.size > preview.size && onSeeAll != null) {
                TextButton(onClick = onSeeAll, modifier = Modifier.testTag("home-libraries-see-all")) {
                    Text(stringResource(R.string.browse_see_all))
                }
            }
        }
        LazyRow(
            state = rowState,
            modifier = Modifier.testTag("home-libraries-row"),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(preview, key = { it.id }) { library ->
                val artwork = if (usePlaceholderArtwork) null else {
                    artworkSession.covers[library.id] ?: bannerCache.displayed(library.id)?.second
                }
                // Every artwork that lands recomposes each tile, and a new image wrapper redraws
                // a tile whose artwork hasn't changed: a refresh on e-ink. Keep the same one.
                val artworkImage = remember(artwork) { artwork?.asImageBitmap() }
                LaunchedEffect(artworkSession, library.id, usePlaceholderArtwork) {
                    if (!usePlaceholderArtwork && !artworkSession.covers.containsKey(library.id)) {
                        val result = resolveHomeLibraryArtwork(
                            library.id, state, bannerCache, allowWarmNetwork,
                            { isHomeScrolling() || rowState.isScrollInProgress },
                            cachedCoverLoader, artworkBooksLoader, artworkCoverLoader
                        )
                        result?.let { bannerCache.remember(library.id, it) }
                        artworkSession.covers[library.id] = result?.second
                    }
                }
                val palette = MaterialTheme.colorScheme
                val alternate = library.id.hashCode() % 2 != 0
                val colors = if (alternate) {
                    listOf(palette.tertiaryContainer, palette.onTertiaryContainer)
                } else {
                    listOf(palette.primaryContainer, palette.onPrimaryContainer)
                }
                Surface(
                    onClick = { onSelect(library.id) },
                    modifier = Modifier.width(196.dp).heightIn(min = 104.dp)
                        .testTag("home-library-${library.id}"),
                    color = colors[0],
                    contentColor = colors[1],
                    shape = MaterialTheme.shapes.large
                ) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 104.dp)) {
                        Box(Modifier.matchParentSize().testTag("home-library-art-${library.id}")) {
                            if (artworkImage == null) {
                                LibraryShelfBackdrop(Modifier.matchParentSize(), colors[0], colors[1])
                            } else {
                                Image(
                                    bitmap = artworkImage,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize().testTag("home-library-cover-${library.id}")
                                )
                            }
                        }
                        Box(
                            Modifier.matchParentSize().background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.08f),
                                    0.52f to Color.Black.copy(alpha = 0.64f),
                                    1f to Color.Black.copy(alpha = 0.94f)
                                )
                            )
                        )
                        Text(
                            library.name,
                            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 14.dp, vertical = 12.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryShelfBackdrop(modifier: Modifier, base: Color, ink: Color) {
    Canvas(modifier) {
        val step = size.width / 8f
        drawRect(Brush.linearGradient(listOf(base, androidx.compose.ui.graphics.lerp(base, ink, 0.38f))))
        for (index in 0..8) {
            val left = (index - 0.35f) * step
            val top = size.height * ((index * 7 % 5) * 0.07f - 0.05f)
            val width = step * (0.76f + (index % 3) * 0.08f)
            val spine = androidx.compose.ui.graphics.lerp(base, ink, 0.14f + (index * 3 % 7) * 0.095f)
            drawRoundRect(
                color = spine,
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(width, size.height - top + 5.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
            )
            for (band in listOf(0.14f, 0.23f, 0.76f)) {
                val y = top + size.height * band
                drawLine(ink.copy(alpha = 0.27f), Offset(left + width * 0.14f, y),
                    Offset(left + width * 0.86f, y), strokeWidth = 1.dp.toPx())
            }
        }
    }
}

private enum class PagedHomeFeedTab(
    @StringRes val labelRes: Int,
    val section: HomeSection
) {
    CURRENTLY_READING(R.string.browse_home_tab_currently_reading, HomeSection.CURRENTLY_READING),
    RECENTLY_ADDED(R.string.browse_home_tab_recently_added, HomeSection.RECENTLY_ADDED_BOOKS),
    RECENTLY_UPDATED(R.string.browse_home_tab_recently_updated, HomeSection.RECENTLY_UPDATED_SERIES),
    RECENTLY_READ(R.string.browse_home_tab_recently_read, HomeSection.RECENTLY_READ)
}

@Composable
private fun <T> OrbitTextTabs(
    tabs: List<T>,
    selected: T,
    labelRes: (T) -> Int,
    testTagPrefix: String,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    pagePosition: (() -> Float)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(49.dp)
            .testTag("${testTagPrefix}_tabs"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            itemsIndexed(tabs, key = { _, tab -> tab.toString() }) { index, tab ->
                val currentPosition = pagePosition?.invoke() ?: selectedIndex(tabs, selected)
                val proximity = (1f - abs(currentPosition - index)).coerceIn(0f, 1f)
                val isSelected = selected == tab
                Column(
                    modifier = Modifier
                        .testTag("${testTagPrefix}_tab_${tab.toString().lowercase()}")
                        .selectable(
                            selected = isSelected,
                            role = Role.Tab,
                            onClick = { onSelected(tab) }
                        )
                        .padding(top = 12.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        stringResource(labelRes(tab)),
                        color = lerp(
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            MaterialTheme.colorScheme.primary,
                            proximity
                        ),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Box(
                        modifier = Modifier
                            .width((32f * proximity).dp)
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = proximity))
                    )
                }
            }
        }
        trailingContent?.let { content ->
            Box(
                modifier = Modifier.padding(start = 8.dp, end = 16.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                content()
            }
        }
    }
}

private fun <T> selectedIndex(tabs: List<T>, selected: T): Float =
    tabs.indexOf(selected).coerceAtLeast(0).toFloat()

@Composable
private fun rememberHorizontalTabPagerFlingBehavior(state: PagerState) =
    PagerDefaults.flingBehavior(
        state = state,
        pagerSnapDistance = PagerSnapDistance.atMost(HorizontalTabPagerTokens.SnapDistancePages),
        snapPositionalThreshold = HorizontalTabPagerTokens.SnapPositionalThreshold
    )

private suspend fun scrollHorizontalTabPager(
    state: PagerState,
    targetPage: Int,
    navigationMotionDisabled: Boolean
) {
    if (navigationMotionDisabled) {
        state.scrollToPage(targetPage)
    } else {
        state.animateScrollToPage(targetPage)
    }
}

@Composable
private fun PagedHomeFeed(
    state: BrowserState,
    modifier: Modifier,
    appPreferences: AppPreferences,
    recentBooksPageLoader: suspend (String, HomeSection, Int) -> LibraryBooksPage,
    seriesCatalogLoader: suspend (SeriesCatalogFilter, Int) -> SeriesCatalogPage,
    catalogImageLoader: suspend (String) -> ByteArray?,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onSeriesSelected: ((String) -> Unit)?,
    onDownload: (BookSummary) -> Unit,
    onCancelDownload: (BookSummary) -> Unit,
    onClearFailedDownload: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?
) {
    val tabs = PagedHomeFeedTab.values().toList()
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val pagerFlingBehavior = rememberHorizontalTabPagerFlingBehavior(pagerState)
    val selectedTab = tabs[pagerState.currentPage]
    val scope = rememberCoroutineScope()
    val navigationMotionDisabled = LocalNavigationMotionDisabled.current
    var prefetchAdjacentPage by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Let the current page win the navigation transition first; pre-composing the neighbouring
        // feed immediately would build two heavy pages in the same frame as the page change.
        delay(NAVIGATION_PREFETCH_DELAY_MILLIS)
        prefetchAdjacentPage = true
    }
    Column(modifier = modifier.fillMaxSize()) {
        OrbitTextTabs(
            tabs = tabs,
            selected = selectedTab,
            labelRes = { it.labelRes },
            testTagPrefix = "home_paged",
            pagePosition = {
                pagerState.currentPage + pagerState.currentPageOffsetFraction
            },
            onSelected = { target ->
                scope.launch {
                    scrollHorizontalTabPager(pagerState, target.ordinal, navigationMotionDisabled)
                }
            }
        )
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("home_paged_pager"),
            key = { tabs[it].name },
            flingBehavior = pagerFlingBehavior,
            beyondViewportPageCount = if (prefetchAdjacentPage) 1 else 0
        ) { page ->
            val section = tabs[page].section
            if (section == HomeSection.RECENTLY_UPDATED_SERIES) {
                HomeSeriesSectionScreen(
                    section = section,
                    books = homeSectionSourceBooks(
                        state = state,
                        section = section,
                        serverWide = true
                    ),
                    state = state,
                    serverWide = true,
                    recentBooksPageLoader = recentBooksPageLoader,
                    seriesCatalogLoader = seriesCatalogLoader,
                    modifier = Modifier.fillMaxSize(),
                    imageLoader = catalogImageLoader,
                    onSeriesSelected = onSeriesSelected?.let { select ->
                        { series -> select(series.id) }
                    }
                )
            } else {
                HomeSectionScreen(
                    section = section,
                    books = homeSectionSourceBooks(
                        state = state,
                        section = section,
                        serverWide = true
                    ),
                    state = state,
                    localOnDeckEnabled = appPreferences.showOnDeckWhenShelfSyncDisabled,
                    serverWide = true,
                    recentBooksPageLoader = recentBooksPageLoader,
                    modifier = Modifier.fillMaxSize(),
                    coverLoader = coverLoader,
                    onBookSelected = onBookSelected,
                    onDownload = onDownload,
                    onCancelDownload = onCancelDownload,
                    onClearFailedDownload = onClearFailedDownload,
                    onDeleteLocalCopy = onDeleteLocalCopy,
                    onMarkAsRead = onMarkAsRead,
                    onMarkAsUnread = onMarkAsUnread,
                    onMarkAsStatus = onMarkAsStatus,
                    showToolbar = false
                )
            }
        }
    }
}

@Composable
private fun HomeFeed(
    state: BrowserState,
    localOnDeckEnabled: Boolean = true,
    books: List<BookSummary> = state.books,
    downloadedLocalBooks: List<BookSummary>? = null,
    modifier: Modifier,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onSeriesSelected: ((String) -> Unit)?,
    onRemoveFromCurrentlyReading: (BookSummary) -> Unit,
    onDownload: ((BookSummary) -> Unit)? = null,
    onCancelDownload: ((BookSummary) -> Unit)? = null,
    onClearFailedDownload: ((BookSummary) -> Unit)? = null,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    onLocalBooksSelected: (() -> Unit)? = null,
    onHomeSectionSelected: ((HomeSection) -> Unit)? = null,
    localBooksLibraryId: String? = null,
    showHeader: Boolean = false
) {
    val libraryScopedBooks = remember(books, localBooksLibraryId) {
        homeFeedBooks(books, localBooksLibraryId)
    }
    // Provider Home shelves are server-wide; filter them before rendering a
    // library Recommended feed instead of reusing aggregate contents.
    val serverShelves = remember(state.homeShelves, localBooksLibraryId) {
        homeFeedShelves(state.homeShelves, localBooksLibraryId)
    }
    val hiddenSections = serverShelves.hiddenSections
    val onDeckEnabled = state.homeShelfPreferences.effectiveOnDeckEnabled(
        localFallbackEnabled = localOnDeckEnabled,
        hasProviderOwnedShelves = serverShelves.isServerProvided
    )
    val currentlyReadingAll = remember(libraryScopedBooks, serverShelves) {
        homeCurrentlyReadingBooks(
            books = libraryScopedBooks,
            providerShelves = serverShelves,
            downloadedLocalBooks = emptyList(),
            usesLocalBooksAsHome = false
        )
    }
    val onDeckAll = remember(
        libraryScopedBooks,
        serverShelves,
        onDeckEnabled
    ) {
        if (!onDeckEnabled) emptyList()
        else if (serverShelves.providesBooks(HomeSection.ON_DECK)) {
            visibleProviderOnDeckBooks(
                providerBooks = serverShelves.booksBySection[HomeSection.ON_DECK].orEmpty(),
                currentBooks = libraryScopedBooks
            )
        } else generatedOnDeckBooks(
            books = libraryScopedBooks,
            enabled = true,
            limit = null
        )
    }
    val wantToReadAll = remember(libraryScopedBooks, serverShelves) {
        if (serverShelves.isServerProvided) serverShelves.booksBySection[HomeSection.WANT_TO_READ].orEmpty()
        else wantToReadBooks(libraryScopedBooks, limit = null)
    }
    val currentlyReading = currentlyReadingAll.take(HOME_PREVIEW_LIMIT)
    val onDeck = onDeckAll.take(HOME_PREVIEW_LIMIT)
    val onDeckSeriesAll = remember(libraryScopedBooks, serverShelves) {
        if (serverShelves.isServerProvided) {
            val seriesBooks = visibleProviderOnDeckBooks(
                providerBooks = serverShelves.seriesBySection[HomeSection.ON_DECK].orEmpty(),
                currentBooks = libraryScopedBooks
            )
            seriesBooks.map { book -> (book.seriesName ?: book.title) to book }
        } else emptyList()
    }
    val wantToRead = wantToReadAll.take(HOME_PREVIEW_LIMIT)
    val localRecency = if (serverShelves.isServerProvided || libraryScopedBooks.isEmpty()) {
        null
    } else key(state.serverUrl, state.profileId, localBooksLibraryId) {
        val preview by produceState<HomeRecencyPreview?>(null, libraryScopedBooks) {
            value = projectHomeRecencyPreview(libraryScopedBooks, HOME_PREVIEW_LIMIT)
        }
        preview
    }

    val recentlyReleasedBooksAll = remember(serverShelves) {
        if (serverShelves.isServerProvided) {
            serverShelves.booksBySection[HomeSection.RECENTLY_RELEASED_BOOKS].orEmpty()
        } else emptyList()
    }
    val recentlyReadAll = remember(libraryScopedBooks, serverShelves) {
        if (serverShelves.isServerProvided) {
            serverShelves.booksBySection[HomeSection.RECENTLY_READ].orEmpty()
        } else recentlyReadBooks(libraryScopedBooks, limit = null)
    }
    val recentlyAddedBooks = remember(serverShelves, localRecency) {
        if (serverShelves.isServerProvided) {
            serverShelves.booksBySection[HomeSection.RECENTLY_ADDED_BOOKS]
                .orEmpty()
                .take(HOME_PREVIEW_LIMIT)
        } else localRecency?.addedBooks.orEmpty()
    }
    val recentlyReleasedBooks = recentlyReleasedBooksAll.take(HOME_PREVIEW_LIMIT)
    val updatedSeries = remember(serverShelves, localRecency) {
        if (serverShelves.isServerProvided) {
            serverShelves.seriesBySection[HomeSection.RECENTLY_UPDATED_SERIES]
                .orEmpty()
                .map { book -> (book.seriesName ?: book.title) to book }
                .take(HOME_PREVIEW_LIMIT)
        } else localRecency?.updatedSeries.orEmpty()
    }
    val recentlyRead = recentlyReadAll.take(HOME_PREVIEW_LIMIT)
    val localBooks = remember(libraryScopedBooks, downloadedLocalBooks, localBooksLibraryId) {
        homeLocalBooksPreview(
            catalogHomeBooks = libraryScopedBooks,
            downloadedBooks = downloadedLocalBooks,
            libraryId = localBooksLibraryId
        )
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val isDebug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val availableMarkAsRead = onMarkAsRead.takeUnless { state.isOfflineSnapshot }
    val availableMarkAsUnread = onMarkAsUnread.takeUnless { state.isOfflineSnapshot }
    val showOnDeckSeries = onDeckSeriesAll.isNotEmpty()
    val showOnDeckBooks = !showOnDeckSeries && onDeck.isNotEmpty()
    val showWantToRead = HomeSection.WANT_TO_READ !in hiddenSections && wantToRead.isNotEmpty()
    val showRecentlyAdded = HomeSection.RECENTLY_ADDED_BOOKS !in hiddenSections && recentlyAddedBooks.isNotEmpty()
    val showRecentlyReleased = HomeSection.RECENTLY_RELEASED_BOOKS !in hiddenSections && recentlyReleasedBooks.isNotEmpty()
    val showUpdatedSeries = updatedSeries.isNotEmpty()
    val showRecentlyRead = HomeSection.RECENTLY_READ !in hiddenSections && recentlyRead.isNotEmpty()
    val listState = rememberLazyListState()
    KeepHomeFeedAtTop(
        listState = listState,
        topRowKey = homeTopRowKey(
            showHeader = showHeader,
            showCurrentlyReading = currentlyReading.isNotEmpty(),
            showOnDeck = showOnDeckSeries || showOnDeckBooks,
            showWantToRead = showWantToRead,
            showRecentlyAdded = showRecentlyAdded,
            showRecentlyReleased = showRecentlyReleased,
            showUpdatedSeries = showUpdatedSeries,
            showRecentlyRead = showRecentlyRead,
            showLocalBooks = localBooks.isNotEmpty()
        )
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Stable keys keep each shelf's state and measured layout when another shelf appears or
        // disappears above it (the local shelf loads late), instead of shifting every slot.
        // KeepHomeFeedAtTop above re-pins a list resting at the top when a shelf appears there.
        if (showHeader) {
            item(key = HOME_ROW_HEADER, contentType = "home-header") {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(stringResource(R.string.browse_home), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        state.libraries.firstOrNull { it.id == state.selectedLibraryId }?.name
                            ?: stringResource(R.string.browse_your_library),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        if (currentlyReading.isNotEmpty()) {
            item(key = HOME_ROW_CURRENTLY_READING, contentType = HOME_FEATURED_BOOK_SHELF) {
                BookShelf(
                    title = if (serverShelves.isServerProvided) {
                        stringResource(R.string.browse_continue_reading)
                    } else {
                        stringResource(R.string.browse_currently_reading)
                    },
                    books = currentlyReading,
                    featuredBook = currentlyReading.first(),
                    coverLoader = coverLoader,
                    onBookSelected = onBookSelected,
                    state = state,
                    onDownload = onDownload,
                    onCancelDownload = onCancelDownload,
                    onClearFailedDownload = onClearFailedDownload,
                    onDeleteLocalCopy = onDeleteLocalCopy,
                    onRemoveFromCurrentlyReading = onRemoveFromCurrentlyReading.takeUnless {
                        state.isOfflineSnapshot
                    },
                    onMarkAsRead = availableMarkAsRead,
                    onMarkAsUnread = availableMarkAsUnread,
                    onMarkAsStatus = onMarkAsStatus,
                    onSeeAll = { onHomeSectionSelected?.invoke(HomeSection.CURRENTLY_READING) }
                )
            }
        }
        if (showOnDeckSeries) item(key = HOME_ROW_ON_DECK, contentType = HOME_SERIES_SHELF) {
            SeriesShelf(stringResource(R.string.browse_on_deck), onDeckSeriesAll.take(HOME_PREVIEW_LIMIT), coverLoader, onSeriesSelected, onSeeAll = { onHomeSectionSelected?.invoke(HomeSection.ON_DECK) })
        } else if (showOnDeckBooks) item(key = HOME_ROW_ON_DECK, contentType = HOME_BOOK_SHELF) {
            BookShelf(stringResource(R.string.browse_on_deck), onDeck, coverLoader, onBookSelected, state = state, onDownload = onDownload, onCancelDownload = onCancelDownload, onClearFailedDownload = onClearFailedDownload, onDeleteLocalCopy = onDeleteLocalCopy, onMarkAsRead = availableMarkAsRead, onMarkAsUnread = availableMarkAsUnread, onMarkAsStatus = onMarkAsStatus, onSeeAll = { onHomeSectionSelected?.invoke(HomeSection.ON_DECK) })
        }
        if (showWantToRead) item(key = HOME_ROW_WANT_TO_READ, contentType = HOME_BOOK_SHELF) {
            BookShelf(stringResource(R.string.browse_want_to_read), wantToRead, coverLoader, onBookSelected, state = state, onDownload = onDownload, onCancelDownload = onCancelDownload, onClearFailedDownload = onClearFailedDownload, onDeleteLocalCopy = onDeleteLocalCopy, onMarkAsRead = availableMarkAsRead, onMarkAsUnread = availableMarkAsUnread, onMarkAsStatus = onMarkAsStatus, onSeeAll = { onHomeSectionSelected?.invoke(HomeSection.WANT_TO_READ) })
        }
        if (showRecentlyAdded) item(key = HOME_ROW_RECENTLY_ADDED, contentType = HOME_BOOK_SHELF) {
            BookShelf(stringResource(R.string.browse_recently_added_books), recentlyAddedBooks, coverLoader, onBookSelected, state = state, onDownload = onDownload, onCancelDownload = onCancelDownload, onClearFailedDownload = onClearFailedDownload, onDeleteLocalCopy = onDeleteLocalCopy, onMarkAsRead = availableMarkAsRead, onMarkAsUnread = availableMarkAsUnread, onMarkAsStatus = onMarkAsStatus, onSeeAll = { onHomeSectionSelected?.invoke(HomeSection.RECENTLY_ADDED_BOOKS) })
        }
        if (showRecentlyReleased) item(key = HOME_ROW_RECENTLY_RELEASED, contentType = HOME_BOOK_SHELF) {
            BookShelf(stringResource(R.string.browse_recently_released_books), recentlyReleasedBooks, coverLoader, onBookSelected, state = state, onDownload = onDownload, onCancelDownload = onCancelDownload, onClearFailedDownload = onClearFailedDownload, onDeleteLocalCopy = onDeleteLocalCopy, onMarkAsRead = availableMarkAsRead, onMarkAsUnread = availableMarkAsUnread, onMarkAsStatus = onMarkAsStatus, onSeeAll = { onHomeSectionSelected?.invoke(HomeSection.RECENTLY_RELEASED_BOOKS) })
        }
        if (showUpdatedSeries) item(key = HOME_ROW_UPDATED_SERIES, contentType = HOME_SERIES_SHELF) { SeriesShelf(stringResource(R.string.browse_recently_updated_series), updatedSeries, coverLoader, onSeriesSelected, onSeeAll = { onHomeSectionSelected?.invoke(HomeSection.RECENTLY_UPDATED_SERIES) }) }
        if (showRecentlyRead) item(key = HOME_ROW_RECENTLY_READ, contentType = HOME_BOOK_SHELF) {
            BookShelf(stringResource(R.string.browse_recently_read_books), recentlyRead, coverLoader, onBookSelected, state = state, onDownload = onDownload, onCancelDownload = onCancelDownload, onClearFailedDownload = onClearFailedDownload, onDeleteLocalCopy = onDeleteLocalCopy, onMarkAsRead = availableMarkAsRead, onMarkAsUnread = availableMarkAsUnread, onMarkAsStatus = onMarkAsStatus, onSeeAll = { onHomeSectionSelected?.invoke(HomeSection.RECENTLY_READ) })
        }
        if (localBooks.isNotEmpty()) item(key = HOME_ROW_LOCAL_BOOKS, contentType = HOME_BOOK_SHELF) {
            BookShelf(
                title = stringResource(R.string.browse_local_books),
                books = localBooks,
                coverLoader = coverLoader,
                onBookSelected = onBookSelected,
                state = state,
                onDownload = onDownload,
                onCancelDownload = onCancelDownload,
                onClearFailedDownload = onClearFailedDownload,
                onDeleteLocalCopy = onDeleteLocalCopy,
                onMarkAsRead = availableMarkAsRead,
                onMarkAsUnread = availableMarkAsUnread, onMarkAsStatus = onMarkAsStatus,
                onSeeAll = onLocalBooksSelected
            )
        }
        if (state.isLoadingBooks) item(key = "home-loading", contentType = "home-loading") { LoadingFeedRow(stringResource(R.string.browse_loading_books)) }
        val hasServerHomeContent = serverShelves.booksBySection.values.any { it.isNotEmpty() } ||
            serverShelves.seriesBySection.values.any { it.isNotEmpty() }
        if (!state.isLoadingBooks && state.books.isEmpty() && !hasServerHomeContent) {
            item(key = "home-empty", contentType = "home-empty") {
                Text(
                    stringResource(R.string.browse_no_books_in_library),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (isDebug) {
            item(key = "home-debug-sync-queue", contentType = "home-debug") {
                Text(
                    "Pending sync queue: ${state.debugPendingProgressCount}",
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outline,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun BookShelf(
    title: String,
    books: List<BookSummary>,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    state: BrowserState? = null,
    onDownload: ((BookSummary) -> Unit)? = null,
    onCancelDownload: ((BookSummary) -> Unit)? = null,
    onClearFailedDownload: ((BookSummary) -> Unit)? = null,
    onRemoveFromCurrentlyReading: ((BookSummary) -> Unit)? = null,
    onDeleteLocalCopy: ((BookSummary) -> Unit)? = null,
    onMarkAsRead: ((BookSummary) -> Unit)? = null,
    onMarkAsUnread: ((BookSummary) -> Unit)? = null,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)? = null,
    onSeeAll: (() -> Unit)? = null,
    featuredBook: BookSummary? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ShelfTitle(title, onSeeAll)
        val card: @Composable (BookSummary) -> Unit = { book ->
                ShelfBookCard(
                    book = book,
                    progressRow = featuredBook != null,
                    leadProgress = book.id == featuredBook?.id,
                    coverLoader = coverLoader,
                    onClick = { onBookSelected(book) },
                    downloadState = state.cardDownloadState(book),
                    onDownload = onDownload?.let { download -> { download(book) } },
                    onCancelDownload = onCancelDownload?.let { cancel -> { cancel(book) } },
                    onClearFailedDownload = onClearFailedDownload?.let { clear -> { clear(book) } },
                    onRemoveFromCurrentlyReading = onRemoveFromCurrentlyReading?.let { remove ->
                        { remove(book) }
                    },
                    onDeleteLocalCopy = onDeleteLocalCopy?.let { delete -> { delete(book) } },
                    onMarkAsRead = onMarkAsRead?.let { mark -> { mark(book) } },
                    onMarkAsUnread = onMarkAsUnread?.let { mark -> { mark(book) } },
                    onMarkAsStatus = onMarkAsStatus?.let { mark -> { statusBook, status -> mark(statusBook, status) } },
                )
        }
        if (featuredBook != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                books.take(3).forEach { book -> androidx.compose.runtime.key(book.id) { card(book) } }
            }
        } else {
            LazyRow(
                modifier = Modifier.testTag("book-shelf-$title"),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) { items(books, key = { "$title-${it.libraryId}:${it.id}" }) { card(it) } }
        }
    }
}

@Composable
private fun SeriesShelf(
    title: String,
    series: List<Pair<String, BookSummary>>,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onSeriesSelected: ((String) -> Unit)?,
    onSeeAll: (() -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ShelfTitle(title, onSeeAll)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(series, key = { "$title-${it.second.libraryId}:${it.second.seriesId ?: it.second.id}" }) { (name, book) ->
                ShelfBookCard(
                    book = book,
                    displayTitle = name,
                    coverLoader = coverLoader,
                    onClick = onSeriesSelected?.let { select ->
                        { select(book.seriesId ?: name) }
                    }
                )
            }
        }
    }
}

@Composable
private fun ShelfTitle(title: String, onSeeAll: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.testTag("shelf_section_title")
        )
        if (onSeeAll != null) {
            TextButton(
                onClick = onSeeAll,
                modifier = Modifier.testTag("home_see_all_${title.lowercase().replace(' ', '_')}")
            ) { Text(stringResource(R.string.browse_see_all)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfBookCard(
    book: BookSummary,
    displayTitle: String = book.title,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onClick: (() -> Unit)?,
    downloadState: CardDownloadState = CardDownloadState(),
    onDownload: (() -> Unit)? = null,
    onCancelDownload: (() -> Unit)? = null,
    onClearFailedDownload: (() -> Unit)? = null,
    onRemoveFromCurrentlyReading: (() -> Unit)? = null,
    onMarkAsRead: (() -> Unit)? = null,
    onMarkAsUnread: (() -> Unit)? = null,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)? = null,
    onDeleteLocalCopy: (() -> Unit)? = null,
    onContinue: (() -> Unit)? = null,
    supportingText: String? = null,
    modifier: Modifier = Modifier,
    progressRow: Boolean = false,
    leadProgress: Boolean = false,
    readingHero: Boolean = false
) {
    val isBookCard = displayTitle == book.title
    val isDownloading = downloadState.isDownloading
    val failed = downloadState.failed
    var showActions by remember(book.id) { mutableStateOf(false) }
    var showStatusMenu by remember(book.id) { mutableStateOf(false) }
    val hasActions = onRemoveFromCurrentlyReading != null || onMarkAsStatus != null || onMarkAsRead != null || onMarkAsUnread != null || (book.isDownloaded && onDeleteLocalCopy != null) || (onDownload != null && !book.isServerMissing) || isDownloading || failed
    val bookTapModifier = Modifier.testTag("book_card_${book.id}").then(modifier)
    val bookTap = if (onClick == null) {
        bookTapModifier
    } else {
        bookTapModifier.combinedClickable(
            onClick = onClick,
            onLongClick = if (hasActions) ({ showActions = true }) else null
        )
    }
    val actions: @Composable () -> Unit = {
            if (hasActions) {
                Box(modifier = Modifier) {
                    IconButton(
                        onClick = { showActions = true },
                        modifier = Modifier.size(BOOK_CARD_OVERFLOW_SIZE)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.browse_more_options_for, book.title)
                        )
                    }
                    DropdownMenu(
                        expanded = showActions,
                        onDismissRequest = { showActions = false }
                    ) {
                        onMarkAsStatus?.let { markAsStatus ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_mark_as)) },
                                onClick = {
                                    showActions = false
                                    showStatusMenu = true
                                }
                            )
                        }
                        if (onMarkAsStatus == null) onMarkAsRead?.let { markAsRead ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_mark_as_read)) },
                                onClick = {
                                    showActions = false
                                    markAsRead()
                                }
                            )
                        }
                        if (onMarkAsStatus == null) onMarkAsUnread?.let { markAsUnread ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_mark_as_unread)) },
                                onClick = {
                                    showActions = false
                                    markAsUnread()
                                }
                            )
                        }
                        onRemoveFromCurrentlyReading?.let { remove ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_remove_from_currently_reading)) },
                                onClick = {
                                    showActions = false
                                    remove()
                                }
                            )
                        }
                        if (isDownloading) onCancelDownload?.let { cancel -> DropdownMenuItem(text = { Text(stringResource(R.string.common_cancel)) }, onClick = { showActions = false; cancel() }) }
                        else if (failed) {
                            if (!book.isServerMissing) onDownload?.let { retry -> DropdownMenuItem(text = { Text(stringResource(R.string.common_retry)) }, onClick = { showActions = false; retry() }) }
                            onClearFailedDownload?.let { clear -> DropdownMenuItem(text = { Text(stringResource(R.string.browse_clear)) }, onClick = { showActions = false; clear() }) }
                        } else if (!book.isDownloaded && !book.isServerMissing && !downloadState.offline) onDownload?.let { download -> DropdownMenuItem(text = { Text(stringResource(R.string.browse_download_local)) }, onClick = { showActions = false; download() }) }
                        if (book.isDownloaded) onDeleteLocalCopy?.let { deleteLocal -> DropdownMenuItem(text = { Text(stringResource(R.string.browse_delete_local)) }, onClick = { showActions = false; deleteLocal() }) }
                    }
                    onMarkAsStatus?.let { markAsStatus ->
                        BookDetailReadingStatusMenu(
                            expanded = showStatusMenu,
                            currentStatus = book.readStatus,
                            onDismissRequest = { showStatusMenu = false },
                            onStatusSelected = { status ->
                                showStatusMenu = false
                                markAsStatus(book, status)
                            }
                        )
                    }
                }
            }
    }
    if (progressRow) {
        val shape = MaterialTheme.shapes.large
        Row(
            modifier = Modifier.fillMaxWidth().clip(shape)
                .background(if (leadProgress) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .then(if (leadProgress) Modifier.testTag("home-featured-book-detail") else Modifier)
                .then(bookTap).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(if (readingHero) 96.dp else if (leadProgress) 56.dp else 40.dp)) {
                BookCover(book, coverLoader, useIntrinsicThumbnailAspectRatio = true)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val textColor = if (leadProgress) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                Text(displayTitle, style = if (readingHero) {
                    MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif)
                } else MaterialTheme.typography.titleMedium, color = textColor,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                book.author?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = textColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (readingHero) {
                    book.progressPercent?.takeIf { it.isFinite() }?.let { percent ->
                        LinearProgressIndicator(progress = { (percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            color = textColor)
                    }
                }
                val progressFormatLabel = bookDetailProgressFormatLabel(book)
                val progressLabel = bookDetailProgressPercentText(book)?.let { percentage ->
                    progressFormatLabel.takeIf { it.isNotBlank() }?.let {
                        stringResource(R.string.browse_format_progress, it, percentage)
                    } ?: stringResource(R.string.browse_book_progress, percentage)
                } ?: bookDetailReadingProgressLabel(book)
                progressLabel?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = textColor)
                }
                onContinue?.let { continueBook ->
                    Button(
                        onClick = continueBook,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("continue-now-reading"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.browse_continue))
                    }
                }
            }
            actions()
        }
        return
    }
    Column(
        modifier = Modifier.width(LocalLibraryCardSize.current.shelfWidth).then(bookTap),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box {
            BookCardCoverSlot(
                book,
                coverLoader,
                targetWidth = LocalLibraryCardSize.current.shelfWidth
            )
            Box(Modifier.align(Alignment.BottomEnd)) { actions() }
        }
        BookAvailableFormatsLabel(book)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                displayTitle,
                modifier = Modifier.weight(1f),
                maxLines = if (isBookCard && book.seriesName.isNullOrBlank()) 3 else 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (supportingText != null) {
            Text(
                supportingText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        } else if (isBookCard) {
            book.seriesName?.takeIf { it.isNotBlank() }?.let { seriesName ->
                Text(
                    seriesName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            book.seriesIndex?.let { index ->
                Text(
                    "#${formatSeriesIndex(index)}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        } else if (!book.author.isNullOrBlank()) {
            Text(
                book.author,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

private val BOOK_CARD_OVERFLOW_SIZE = 40.dp

internal val BOOK_CARD_COVER_SLOT_ASPECT_RATIO = CoverAspectRatio.PORTRAIT.widthToHeight
internal fun bookCardCoverSlotAspectRatio(
    coverAspectRatio: CoverAspectRatio,
    useBookAspectRatio: Boolean
): Float = if (useBookAspectRatio) {
    coverAspectRatio.widthToHeight
} else {
    BOOK_CARD_COVER_SLOT_ASPECT_RATIO
}
internal val BOOK_CARD_COVER_ALIGNMENT: Alignment = Alignment.BottomCenter

@Composable
internal fun BookCardCoverSlot(
    book: BookSummary,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    targetWidth: androidx.compose.ui.unit.Dp? = null,
    useBookAspectRatioForSlot: Boolean = false
) {
    val density = LocalDensity.current
    val targetSize = remember(targetWidth, book.coverAspectRatio, density) {
        targetWidth?.let { width ->
            val pixelWidth = with(density) { width.roundToPx() }.coerceAtLeast(1)
            val pixelHeight = with(density) {
                (width / book.coverAspectRatio.widthToHeight).roundToPx()
            }.coerceAtLeast(1)
            IntSize(pixelWidth, pixelHeight)
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(BOOK_CARD_COVER_SLOT_ASPECT_RATIO),
        contentAlignment = BOOK_CARD_COVER_ALIGNMENT
    ) {
        BookCover(
            book = book,
            coverLoader = coverLoader,
            targetSize = targetSize,
            fallbackAspectRatio = bookCardCoverSlotAspectRatio(
                coverAspectRatio = book.coverAspectRatio,
                useBookAspectRatio = useBookAspectRatioForSlot
            ),
            useIntrinsicThumbnailAspectRatio = true
        )
    }
}

@Composable
private fun BookCover(
    book: BookSummary,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    targetSize: IntSize? = null,
    progressPercentOverride: Float? = book.progressPercent,
    useIntrinsicAspectRatio: Boolean = false,
    fallbackAspectRatio: Float = book.coverAspectRatio.widthToHeight,
    useIntrinsicThumbnailAspectRatio: Boolean = false
) {
    val targetWidth = targetSize?.width ?: DEFAULT_COVER_DECODE_WIDTH
    val targetHeight = targetSize?.height ?: DEFAULT_COVER_DECODE_HEIGHT
    // Start from the cached bitmap, like CatalogImage. Starting from null drew a placeholder frame
    // and then a second one on every return to a screen, and each is a full refresh on e-ink.
    val cachedBitmap = remember(
        book.id,
        book.mediaKind,
        book.coverUrl,
        book.audiobookCoverUrl,
        book.updatedAtMillis,
        targetWidth,
        targetHeight
    ) {
        coverBitmapCache.get(coverBitmapCacheKey(book, targetWidth, targetHeight))
    }
    val bitmap by produceState<Bitmap?>(
        initialValue = cachedBitmap,
        book.id,
        book.mediaKind,
        book.coverUrl,
        book.audiobookCoverUrl,
        book.updatedAtMillis,
        targetWidth,
        targetHeight
    ) {
        value = loadScaledCover(book, coverLoader, targetWidth, targetHeight)
    }
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }
    val thumbnailAspectRatio = imageBitmap?.let {
        thumbnailIntrinsicCoverAspectRatio(it.width, it.height)
    }
    val useIntrinsicThumbnail = useIntrinsicThumbnailAspectRatio && thumbnailAspectRatio != null
    val resolvedThumbnailAspectRatio = thumbnailAspectRatio ?: CoverAspectRatio.PORTRAIT.widthToHeight
    val displayAspectRatio = when {
        useIntrinsicThumbnail -> resolvedThumbnailAspectRatio
        useIntrinsicThumbnailAspectRatio && imageBitmap != null ->
            CoverAspectRatio.PORTRAIT.widthToHeight
        useIntrinsicAspectRatio && imageBitmap != null ->
            intrinsicCoverAspectRatio(imageBitmap.width, imageBitmap.height)
        else -> fallbackAspectRatio
    }
    val useFittedImage = imageBitmap != null && (useIntrinsicAspectRatio || useIntrinsicThumbnail)
    val colors = listOf(
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer
    )
    val coverDescription = stringResource(R.string.browse_cover_for, book.title)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (useFittedImage) {
                    Modifier.wrapContentHeight()
                } else {
                    Modifier.aspectRatio(displayAspectRatio)
                }
            )
            .testTag("book-cover-${book.id}")
            .clip(MaterialTheme.shapes.small)
            .background(Brush.linearGradient(colors))
            .semantics { contentDescription = coverDescription },
        contentAlignment = Alignment.Center
    ) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = coverDescription,
                modifier = if (useFittedImage) {
                    Modifier.fillMaxWidth().wrapContentHeight()
                } else {
                    Modifier.fillMaxSize()
                },
                contentScale = if (useFittedImage) ContentScale.Fit else ContentScale.Crop
            )
        } else {
        Text(
            book.title.take(1).uppercase(),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            style = MaterialTheme.typography.displaySmall
        )
        }
        progressPercentOverride?.takeIf { it.isFinite() && it > 0f }?.let { progress ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(progress.coerceIn(0f, 100f) / 100f)
                    .height(5.dp)
                    .background(MaterialTheme.colorScheme.primary)
                    .testTag("book-cover-progress-overlay")
            )
        }
        if (book.isServerMissing) {
            val missingBookDescription =
                stringResource(R.string.browse_missing_cd, book.title)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCCFFC107))
                    .semantics {
                        contentDescription = missingBookDescription
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.browse_missing),
                    color = Color(0xFF3E2723),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

internal fun intrinsicCoverAspectRatio(width: Int, height: Int): Float {
    if (width <= 0 || height <= 0) return CoverAspectRatio.PORTRAIT.widthToHeight
    return (width.toFloat() / height.toFloat()).coerceIn(1f / 3f, 3f)
}

internal fun thumbnailIntrinsicCoverAspectRatio(width: Int, height: Int): Float? {
    if (width <= 0 || height <= 0) return null
    val ratio = width.toFloat() / height.toFloat()
    return ratio.takeIf { it in (1f / 3f)..3f }
}

private suspend fun loadScaledCover(
    book: BookSummary,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    targetWidth: Int,
    targetHeight: Int
): Bitmap? {
    val key = coverBitmapCacheKey(book, targetWidth, targetHeight)
    coverBitmapCache.get(key)?.let { return it }
    val lock = coverLoadLocks[(key.hashCode() and Int.MAX_VALUE) % coverLoadLocks.size]
    return lock.withLock {
        coverBitmapCache.get(key)?.let { return@withLock it }
        repeat(2) { attempt ->
            val bytes = try {
                coverLoader(book)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                null
            }
            val bitmap = if (bytes != null && bytes.isNotEmpty()) {
                try {
                    withContext(Dispatchers.Default) {
                        decodeCoverBitmap(bytes, targetWidth = targetWidth, targetHeight = targetHeight)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }
            if (bitmap != null) {
                coverBitmapCache.put(key, bitmap)
                return@withLock bitmap
            }
            if (attempt == 0) delay(120)
        }
        null
    }
}

internal fun coverBitmapCacheKey(
    book: BookSummary,
    targetWidth: Int = DEFAULT_COVER_DECODE_WIDTH,
    targetHeight: Int = DEFAULT_COVER_DECODE_HEIGHT
): String = buildString {
    append(coverBitmapSourceIdentity(book))
    book.localPath?.let { append("#local=").append(it) }
    book.updatedAtMillis?.let { append("#updated=").append(it) }
    append("#target=").append(targetWidth).append('x').append(targetHeight)
}

internal fun coverBitmapSourceIdentity(book: BookSummary): String {
    val sourceUrl = if (book.mediaKind == MediaKind.AUDIO) {
        book.audiobookCoverUrl ?: book.coverUrl
    } else {
        book.coverUrl ?: book.audiobookCoverUrl
    }
    return "${book.mediaKind}:${sourceUrl ?: "book:${book.id}"}"
}

internal fun decodeCoverBitmap(bytes: ByteArray, targetWidth: Int, targetHeight: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = calculateCoverSampleSize(
            width = bounds.outWidth,
            height = bounds.outHeight,
            targetWidth = targetWidth,
            targetHeight = targetHeight
        )
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

internal fun calculateCoverSampleSize(
    width: Int,
    height: Int,
    targetWidth: Int,
    targetHeight: Int
): Int {
    var sampleSize = 1
    while (width / (sampleSize * 2) >= targetWidth && height / (sampleSize * 2) >= targetHeight) {
        sampleSize *= 2
    }
    return sampleSize
}

@Composable
private fun SearchResults(
    books: List<BookSummary>,
    state: BrowserState,
    modifier: Modifier,
    isSearching: Boolean,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onDownload: (BookSummary) -> Unit,
    onCancelDownload: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    onClearFailedDownload: (BookSummary) -> Unit = {}
) {
    LibraryBookList(
        title = stringResource(R.string.browse_search_results),
        books = books,
        state = state,
        modifier = modifier,
        isLoading = isSearching,
        coverLoader = coverLoader,
        onBookSelected = onBookSelected,
        onDownload = onDownload,
        onCancelDownload = onCancelDownload,
        onDeleteLocalCopy = onDeleteLocalCopy,
        onMarkAsRead = onMarkAsRead,
        onMarkAsUnread = onMarkAsUnread,
        onMarkAsStatus = onMarkAsStatus,
        onClearFailedDownload = onClearFailedDownload
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
private fun LibraryContentScreen(
    state: BrowserState,
    tab: LibraryTab,
    onTabChange: (LibraryTab) -> Unit,
    libraryRecommendationsAvailable: Boolean = true,
    modifier: Modifier,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onLoadMoreLibraryBooks: () -> Unit,
    completeLibraryCatalogOnBrowseOpenAvailable: Boolean,
    onLoadCompleteLibraryOnBrowseOpen: () -> Unit,
    onNavigateCatalogFeed: (List<CatalogNavigationTarget>) -> Unit,
    onNavigateCatalogBack: () -> Unit,
    libraryBookCatalogAvailable: Boolean,
    libraryCatalogNavigationAvailable: Boolean,
    seriesCatalogLoader: suspend (SeriesCatalogFilter, Int) -> SeriesCatalogPage,
    seriesDetailLoader: (suspend (String, String?) -> SeriesDetailInfo?)? = null,
    catalogImageLoader: suspend (String) -> ByteArray?,
    localBooksLoader: suspend () -> List<BookSummary>?,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    bookDetailLoader: suspend (BookSummary) -> BookDetailInfo?,
    onBookSelected: (BookSummary) -> Unit,
    onSeriesSelected: ((String, String?) -> Unit)?,
    onRemoveFromCurrentlyReading: (BookSummary) -> Unit,
    onDownload: ((BookSummary) -> Unit)? = null,
    onBulkDownload: ((String, List<BookSummary>) -> Unit)? = null,
    onCancelDownload: ((BookSummary) -> Unit)? = null,
    onClearFailedDownload: ((BookSummary) -> Unit)? = null,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onDeleteLocalCopies: (List<BookSummary>) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    appPreferences: AppPreferences,
    onAppPreferencesChange: (AppPreferences) -> Unit,
    onLocalBooksSelected: () -> Unit,
    onHomeSectionSelected: (HomeSection) -> Unit
) {
    val downloadedLocalBooks = rememberLocalBooksShelf(state, localBooksLoader).books
    LaunchedEffect(tab, state.selectedLibraryId) {
        if (tab == LibraryTab.BROWSE && state.books.isEmpty() && !state.isCatalogComplete && !state.isCatalogSyncing) {
            onLoadMoreLibraryBooks()
        }
    }
    var completeCatalogLoadStarted by remember(state.serverUrl, state.profileId, state.selectedLibraryId) {
        mutableStateOf(false)
    }
    LaunchedEffect(
        tab,
        state.isRefreshing,
        state.isLoadingBooks,
        state.isCatalogSyncing,
        state.isCatalogComplete,
        state.selectedLibraryId
    ) {
        if (tab != LibraryTab.BROWSE || state.isRefreshing) {
            completeCatalogLoadStarted = false
            return@LaunchedEffect
        }
        if (tab == LibraryTab.BROWSE &&
            completeLibraryCatalogOnBrowseOpenAvailable &&
            state.selectedLibraryId != null &&
            !completeCatalogLoadStarted &&
            !state.isLoadingBooks &&
            !state.isCatalogSyncing &&
            !state.isCatalogComplete
        ) {
            completeCatalogLoadStarted = true
            onLoadCompleteLibraryOnBrowseOpen()
        }
    }
    val libraryDownloadCandidates = remember(state.books, state.selectedLibraryId) {
        booksDownloadableForLibrary(state.books, state.selectedLibraryId)
    }
    var showLibraryFileSelection by remember(state.selectedLibraryId) { mutableStateOf(false) }
    var libraryFileSelectionCandidates by remember(state.selectedLibraryId) {
        mutableStateOf<List<BookSummary>?>(null)
    }
    val activeLibraryFileSelectionCandidates = libraryFileSelectionCandidates ?: libraryDownloadCandidates
    val selectedLibraryName = state.libraries
        .firstOrNull { it.id == state.selectedLibraryId }
        ?.name
        ?: stringResource(R.string.browse_library)
    val libraryDownloadScopeLabel = stringResource(R.string.browse_the_selected_library)
    var librarySelectedFileIds by remember(state.selectedLibraryId) { mutableStateOf(emptySet<String>()) }
    var libraryFrozenSelection by remember(state.selectedLibraryId) { mutableStateOf<List<BookSummary>>(emptyList()) }
    var libraryDownloadConfirmStep by remember(state.selectedLibraryId) { mutableStateOf(0) }
    var pendingLibraryLocalDeletes by remember(state.selectedLibraryId) {
        mutableStateOf<List<BookSummary>?>(null)
    }
    val libraryLocalCopies = remember(libraryDownloadCandidates, state.localFilePathOverrides) {
        localCopiesForBulkAction(
            books = libraryDownloadCandidates,
            localFilePathOverrides = state.localFilePathOverrides
        )
    }
    val libraryActiveFileIds = remember(libraryDownloadCandidates, state.downloadingFileIds) {
        libraryDownloadCandidates
            .mapNotNull { it.fileId }
            .filterTo(linkedSetOf()) { it in state.downloadingFileIds }
    }
    val libraryFrozenFileIds = libraryFrozenSelection.mapNotNull { it.fileId }
    val libraryProgressFileIds = if (libraryFrozenFileIds.any { it in libraryActiveFileIds }) {
        libraryFrozenFileIds
    } else {
        libraryActiveFileIds.toList()
    }
    // Only whether a download runs is read here; the indicator reads the progress itself.
    val libraryDownloadActive = libraryProgressFileIds.any { it in state.downloadingFileIds }
    if (showLibraryFileSelection) {
        SeriesFileSelectionDialog(
            title = stringResource(R.string.browse_select_library_downloads),
            confirmLabel = R.string.browse_download_library,
            candidates = activeLibraryFileSelectionCandidates,
            bookDetailLoader = bookDetailLoader,
            selectedFileIds = librarySelectedFileIds,
            onSelectedFileIdsChange = { librarySelectedFileIds = it },
            onDismissRequest = {
                showLibraryFileSelection = false
                libraryFileSelectionCandidates = null
            },
            onConfirm = { selection ->
                libraryFrozenSelection = selection
                showLibraryFileSelection = false
                libraryFileSelectionCandidates = null
                if (libraryFrozenSelection.isNotEmpty()) libraryDownloadConfirmStep = 1
            }
        )
    }
    if (libraryDownloadConfirmStep == 1) {
        AlertDialog(
            onDismissRequest = { libraryDownloadConfirmStep = 0 },
            title = { Text(stringResource(R.string.browse_download_library_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.browse_download_files_message,
                        libraryFrozenSelection.size
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { libraryDownloadConfirmStep = 2 },
                    modifier = Modifier.testTag("confirm-download-library-step1")
                ) { Text(stringResource(R.string.common_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { libraryDownloadConfirmStep = 0 }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    } else if (libraryDownloadConfirmStep == 2) {
        AlertDialog(
            onDismissRequest = { libraryDownloadConfirmStep = 0 },
            title = { Text(stringResource(R.string.browse_are_you_sure)) },
            text = {
                Text(stringResource(R.string.browse_download_library_full_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        libraryDownloadConfirmStep = 0
                        onBulkDownload?.invoke(libraryDownloadScopeLabel, libraryFrozenSelection)
                    },
                    modifier = Modifier.testTag("confirm-download-library-step2")
                ) { Text(stringResource(R.string.common_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { libraryDownloadConfirmStep = 0 }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
    pendingLibraryLocalDeletes?.let { books ->
        AlertDialog(
            onDismissRequest = { pendingLibraryLocalDeletes = null },
            title = {
                Text(
                    if (books.size == 1) {
                        stringResource(R.string.browse_delete_local_copy_title)
                    } else {
                        stringResource(R.string.browse_delete_local_copies_title, books.size)
                    }
                )
            },
            text = {
                Text(stringResource(R.string.browse_delete_files_full_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingLibraryLocalDeletes = null
                        onDeleteLocalCopies(books)
                    },
                    modifier = Modifier.testTag("confirm-delete-library-local-copies")
                ) { Text(stringResource(R.string.browse_delete_local)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingLibraryLocalDeletes = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
    val libraryTabBookCount = state.booksTotal ?: state.books.size
    val loadedSeriesCount = remember(state.books) {
        state.books
            .mapNotNull { it.seriesId ?: it.seriesName }
            .filter { it.isNotBlank() }
            .distinct()
            .size
    }
    val libraryTabSeriesCount = librarySeriesCount(
        totalBooks = state.booksTotal,
        loadedBookCount = state.books.size,
        serverSeriesTotal = state.booksSeriesTotal,
        loadedSeriesCount = loadedSeriesCount
    )
    PullToRefreshLayout(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            val browseContent: @Composable () -> Unit = {
                if (!libraryBookCatalogAvailable) {
                    SeriesCatalogScreen(
                        catalogScope = state.serverUrl to state.profileId,
                        sessionGeneration = state.sessionGeneration,
                        query = "",
                        initialFilter = SeriesCatalogFilter(libraryId = state.selectedLibraryId),
                        persistenceKey = "library-series-${state.selectedLibraryId}",
                        appPreferences = appPreferences,
                        onAppPreferencesChange = onAppPreferencesChange,
                        libraryOptions = state.libraries,
                        books = state.books,
                        loadAllPages = false,
                        initialLoadIncludeCounts = false,
                        showSeriesCounts = false,
                        showLibraryFilter = seriesCatalogShowsLibraryFilter(isLibraryScreen = true),
                        initialCatalogPage = seriesCatalogInitialRequestPage(isKavitaLibrary = true),
                        cacheRevision = state.catalogRefreshedAtMillis ?: 0L,
                        seriesCountHint = libraryTabSeriesCount,
                        modifier = Modifier.fillMaxSize(),
                        loader = seriesCatalogLoader,
                        imageLoader = catalogImageLoader,
                        bookDetailLoader = bookDetailLoader,
                        seriesDetailLoader = seriesDetailLoader,
                        onBulkDownload = onBulkDownload,
                        onDeleteLocalCopies = onDeleteLocalCopies,
                        onMarkAsStatus = onMarkAsStatus,
                        onSeriesSelected = onSeriesSelected?.let { select ->
                            { series -> select(series.id, series.name) }
                        }
                    )
                } else {
                    LibraryBrowseScreen(
                        state = state,
                        modifier = Modifier.fillMaxSize(),
                        onLoadMoreLibraryBooks = onLoadMoreLibraryBooks,
                        onNavigateCatalogFeed = onNavigateCatalogFeed,
                        onNavigateCatalogBack = onNavigateCatalogBack,
                        libraryCatalogNavigationAvailable = libraryCatalogNavigationAvailable,
                        coverLoader = coverLoader,
                        onBookSelected = onBookSelected,
                        onSeriesSelected = onSeriesSelected?.let { select ->
                            { seriesKey -> select(seriesKey, null) }
                        },
                        onDownload = onDownload,
                        onDownloadSelected = onBulkDownload?.let {
                            { books ->
                                val candidates = selectedBulkDownloadCandidates(
                                    libraryDownloadCandidates,
                                    books
                                )
                                libraryFileSelectionCandidates = candidates
                                librarySelectedFileIds = defaultSeriesFileSelection(candidates)
                                showLibraryFileSelection = true
                            }
                        },
                        onCancelDownload = onCancelDownload,
                        onClearFailedDownload = onClearFailedDownload,
                        onDeleteLocalCopy = onDeleteLocalCopy,
                        onDeleteLocalCopies = onDeleteLocalCopies,
                        onMarkAsRead = onMarkAsRead,
                        onMarkAsUnread = onMarkAsUnread,
                        onMarkAsStatus = onMarkAsStatus,
                        appPreferences = appPreferences,
                        onAppPreferencesChange = onAppPreferencesChange,
                        browseLibraryName = selectedLibraryName,
                        onDownloadLibrary = onBulkDownload?.let {
                            {
                                libraryFileSelectionCandidates = null
                                librarySelectedFileIds =
                                    defaultSeriesFileSelection(libraryDownloadCandidates)
                                showLibraryFileSelection = true
                            }
                        },
                        downloadLibraryEnabled = state.isCatalogComplete &&
                            !state.isCatalogSyncing &&
                            hasSelectableBulkDownloads(libraryDownloadCandidates) &&
                            libraryActiveFileIds.isEmpty(),
                        onDeleteLibraryLocalCopies = if (libraryLocalCopies.isNotEmpty()) {
                            { onDeleteLocalCopies(libraryLocalCopies) }
                        } else {
                            null
                        },
                        deleteLibraryLocalCopiesEnabled = libraryActiveFileIds.isEmpty(),
                        headerContent = {
                            if (libraryDownloadActive) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    CollectionDownloadProgressFor(
                                        state = state,
                                        fileIds = libraryProgressFileIds,
                                        completedFileIds = libraryLocalCopies.mapNotNullTo(mutableSetOf()) { it.fileId },
                                        testTag = "library-download-progress"
                                    )
                                }
                            }
                        }
                    )
                }
            }
            val tabs = LibraryTab.values().toList()
            if (libraryRecommendationsAvailable) {
                val pagerState = rememberPagerState(
                    initialPage = tab.ordinal,
                    pageCount = { tabs.size }
                )
                val pagerFlingBehavior = rememberHorizontalTabPagerFlingBehavior(pagerState)
                val navigationMotionDisabled = LocalNavigationMotionDisabled.current
                val scope = rememberCoroutineScope()
                var pagerTab by remember { mutableStateOf(tab) }
                var prefetchAdjacentPage by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    // Recommended and Browse both contain full feeds. Serializing their initial
                    // composition keeps the navigation animation from competing with both feeds.
                    delay(NAVIGATION_PREFETCH_DELAY_MILLIS)
                    prefetchAdjacentPage = true
                }
                LaunchedEffect(tab, navigationMotionDisabled) {
                    if (tab != pagerTab) {
                        pagerTab = tab
                        scrollHorizontalTabPager(pagerState, tab.ordinal, navigationMotionDisabled)
                    }
                }
                LaunchedEffect(pagerState.settledPage) {
                    val settledTab = tabs[pagerState.settledPage]
                    if (settledTab != pagerTab) {
                        pagerTab = settledTab
                        onTabChange(settledTab)
                    }
                }
                val visibleTab = tabs[pagerState.currentPage]
                LibraryTabsAndCountRow(
                    selected = visibleTab,
                    bookCount = libraryTabBookCount,
                    seriesCount = libraryTabSeriesCount,
                    onSelected = { target ->
                        if (target != pagerTab) {
                            pagerTab = target
                            onTabChange(target)
                            scope.launch {
                                scrollHorizontalTabPager(pagerState, target.ordinal, navigationMotionDisabled)
                            }
                        }
                    },
                    pagePosition = {
                        pagerState.currentPage + pagerState.currentPageOffsetFraction
                    }
                )
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("library_tab_pager"),
                    key = { tabs[it].name },
                    flingBehavior = pagerFlingBehavior,
                    beyondViewportPageCount = if (prefetchAdjacentPage) 1 else 0
                ) { page ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("library_page_${tabs[page].name.lowercase()}")
                    ) {
                        when (tabs[page]) {
                            LibraryTab.RECOMMENDED -> HomeFeed(
                                state = state,
                                localOnDeckEnabled = appPreferences.showOnDeckWhenShelfSyncDisabled,
                                downloadedLocalBooks = downloadedLocalBooks,
                                modifier = Modifier.fillMaxSize(),
                                coverLoader = coverLoader,
                                onBookSelected = onBookSelected,
                                onSeriesSelected = onSeriesSelected?.let { select ->
                                    { seriesKey -> select(seriesKey, null) }
                                },
                                onRemoveFromCurrentlyReading = onRemoveFromCurrentlyReading,
                                onDownload = onDownload,
                                onCancelDownload = onCancelDownload,
                                onClearFailedDownload = onClearFailedDownload,
                                onDeleteLocalCopy = onDeleteLocalCopy,
                                onMarkAsRead = onMarkAsRead,
                                onMarkAsUnread = onMarkAsUnread,
                                onMarkAsStatus = onMarkAsStatus,
                                onHomeSectionSelected = onHomeSectionSelected,
                                onLocalBooksSelected = onLocalBooksSelected,
                                localBooksLibraryId = state.selectedLibraryId,
                                showHeader = false
                            )
                            LibraryTab.BROWSE -> browseContent()
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    browseContent()
                }
            }
        }
    }
}

private data class CollectionsCatalogLoadResult(
    val entries: List<BookCollection>,
    val errors: List<Throwable>
)

private data class CollectionsCatalogLoadAttempt<T>(
    val value: List<T>,
    val error: Throwable?
)

private suspend fun loadCollectionsCatalogEntries(
    collectionsAvailable: Boolean,
    collectionsLoader: suspend () -> List<BookCollection>,
    smartScopesAvailable: Boolean,
    smartScopesLoader: suspend () -> List<SmartScope>,
    collectionBooksPageLoader: suspend (String, Int) -> LibraryBooksPage,
    smartScopeBooksPageLoader: suspend (Long, Int) -> LibraryBooksPage,
    enrichCounts: Boolean = true
): CollectionsCatalogLoadResult {
    val errors = mutableListOf<Throwable>()
    val (regularCollections, smartScopes) = coroutineScope {
        val regular = async {
            if (collectionsAvailable) {
                try {
                    CollectionsCatalogLoadAttempt(collectionsLoader(), null)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    CollectionsCatalogLoadAttempt<BookCollection>(emptyList(), error)
                }
            } else {
                CollectionsCatalogLoadAttempt<BookCollection>(emptyList(), null)
            }
        }
        val scopes = async {
            if (smartScopesAvailable) {
                try {
                    CollectionsCatalogLoadAttempt(
                        smartScopesLoader().map { scope ->
                            BookCollection(
                                id = scope.id.toString(),
                                name = scope.name,
                                bookCount = scope.bookCount,
                                description = scope.description,
                                kind = BookCollectionKind.SMART_SCOPE
                            )
                        },
                        null
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    CollectionsCatalogLoadAttempt<BookCollection>(emptyList(), error)
                }
            } else {
                CollectionsCatalogLoadAttempt<BookCollection>(emptyList(), null)
            }
        }
        val regularResult = regular.await()
        val scopesResult = scopes.await()
        regularResult.error?.let(errors::add)
        scopesResult.error?.let(errors::add)
        regularResult.value to scopesResult.value
    }
    val entries = (regularCollections + smartScopes).distinctBy(BookCollection::key)
    if (!enrichCounts) {
        return CollectionsCatalogLoadResult(entries, errors)
    }
    val enrichedEntries = entries.map { entry ->
        if (entry.bookCount != null) {
            entry
        } else {
            try {
                var page = 0
                var count = 0
                var reportedTotal: Int? = null
                var complete = false
                while (!complete && page < 1000) {
                    val result = when (entry.kind) {
                        BookCollectionKind.COLLECTION -> collectionBooksPageLoader(entry.id, page)
                        BookCollectionKind.SMART_SCOPE -> {
                            val scopeId = entry.id.toLongOrNull()
                                ?: throw IllegalStateException("Invalid smart scope identifier.")
                            smartScopeBooksPageLoader(scopeId, page)
                        }
                    }
                    reportedTotal = result.total
                    if (reportedTotal == null) count += result.items.size
                    complete = reportedTotal != null || result.isComplete || result.items.isEmpty()
                    page++
                    if (!complete) yield()
                }
                entry.copy(bookCount = reportedTotal ?: count)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                errors += error
                entry
            }
        }
    }
    return CollectionsCatalogLoadResult(enrichedEntries, errors)
}

@Composable
private fun CollectionsCatalogScreen(
    serverUrl: String,
    profileId: String?,
    collectionsLoader: suspend () -> List<BookCollection>,
    collectionsAvailable: Boolean,
    smartScopesLoader: suspend () -> List<SmartScope>,
    smartScopesAvailable: Boolean,
    collectionBooksPageLoader: suspend (String, Int) -> LibraryBooksPage,
    smartScopeBooksPageLoader: suspend (Long, Int) -> LibraryBooksPage,
    cachedCollections: List<BookCollection>,
    cachedAtMillis: Long,
    cacheKey: String = "default",
    cacheRevision: Long = 0L,
    onCollectionsLoaded: (List<BookCollection>, Long?) -> Unit,
    onCollectionSelected: (BookCollection) -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val processCacheKey = CollectionsCatalogUiCacheKey(cacheKey, cacheRevision)
    val processCached = remember(serverUrl, profileId, processCacheKey) {
        collectionsCatalogUiCache.get(processCacheKey)
    }
    val initialFetchedAtMillis = processCached?.fetchedAtElapsedMillis ?: cachedAtMillis
    val cacheIsFresh = initialFetchedAtMillis > 0L &&
        SystemClock.elapsedRealtime() - initialFetchedAtMillis < COLLECTION_CATALOG_CACHE_TTL_MILLIS
    var collections by remember(serverUrl, profileId, cacheKey) {
        mutableStateOf(
            processCached?.entries
                ?: cachedCollections.takeIf { it.isNotEmpty() || cacheIsFresh }
        )
    }
    var loadError by remember(serverUrl, profileId, cacheKey) { mutableStateOf<String?>(null) }
    var isLoading by remember(serverUrl, profileId, cacheKey) { mutableStateOf(!cacheIsFresh) }
    var isRefreshing by remember(serverUrl, profileId, cacheKey) { mutableStateOf(false) }
    var refreshRequest by remember(serverUrl, profileId, cacheKey) { mutableIntStateOf(0) }
    LaunchedEffect(
        serverUrl,
        profileId,
        collectionsAvailable,
        smartScopesAvailable,
        processCacheKey,
        refreshRequest
    ) {
        if (refreshRequest == 0 && cacheIsFresh) {
            return@LaunchedEffect
        }
        isLoading = collections == null
        try {
            val loaded = UiCacheForegroundLoads.run {
                withContext(Dispatchers.IO) {
                    loadCollectionsCatalogEntries(
                        collectionsAvailable = collectionsAvailable,
                        collectionsLoader = collectionsLoader,
                        smartScopesAvailable = smartScopesAvailable,
                        smartScopesLoader = smartScopesLoader,
                        collectionBooksPageLoader = collectionBooksPageLoader,
                        smartScopeBooksPageLoader = smartScopeBooksPageLoader
                    )
                }
            }
            val entries = loaded.entries
            val errors = loaded.errors.map {
                it.message ?: context.getString(R.string.browse_collections_load_failed)
            }
            if (errors.isEmpty() || collections == null) {
                collections = entries
                val fetchedAtMillis = SystemClock.elapsedRealtime().takeIf { errors.isEmpty() }
                fetchedAtMillis?.let { fetchedAt ->
                    collectionsCatalogUiCache.put(
                        processCacheKey,
                        CollectionsCatalogUiCacheValue(entries, fetchedAt)
                    )
                }
                onCollectionsLoaded(entries, fetchedAtMillis)
            }
            loadError = errors.distinct().joinToString("\n").takeIf(String::isNotBlank)
        } finally {
            isLoading = false
            isRefreshing = false
        }
    }

    val showSkeleton = rememberDelayedSkeletonVisible(
        isLoading = isLoading &&
            collections == null &&
            (collectionsAvailable || smartScopesAvailable)
    )
    PullToRefreshLayout(
        isRefreshing = isRefreshing,
        onRefresh = {
            if (!isRefreshing) {
                isRefreshing = true
                refreshRequest++
            }
        },
        modifier = modifier
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("collections_catalog_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    stringResource(R.string.browse_choose_collection),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    stringResource(R.string.browse_choose_collection_summary),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (showSkeleton) {
                item {
                    CatalogLoadingPlaceholder(
                        modifier = Modifier.fillMaxWidth().height(140.dp)
                    )
                }
            }
            loadError?.let { message ->
                item {
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
            }
            if (
                collections.isNullOrEmpty() &&
                (!isLoading || (!collectionsAvailable && !smartScopesAvailable))
            ) {
                item {
                    Text(
                        stringResource(R.string.browse_no_collections),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(collections.orEmpty(), key = BookCollection::key) { collection ->
                ListItem(
                    headlineContent = { Text(collection.name) },
                    supportingContent = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                collection.bookCount?.let {
                                    pluralStringResource(R.plurals.browse_collection_book_count, it, it)
                                } ?: stringResource(R.string.browse_collection_book_count_unavailable),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            collection.description?.takeIf(String::isNotBlank)?.let { description ->
                                Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (collection.kind == BookCollectionKind.SMART_SCOPE) {
                                Text(
                                    stringResource(R.string.browse_smart_scope_label),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    leadingContent = {
                        Icon(
                            Icons.Default.CollectionsBookmark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    modifier = Modifier
                        .clickable { onCollectionSelected(collection) }
                        .testTag("collection_item_${collection.key}")
                )
            }
        }
    }
}

@Composable
private fun CollectionBooksScreen(
    collection: BookCollection,
    state: BrowserState,
    collectionBooksPageLoader: suspend (String, Int) -> LibraryBooksPage,
    smartScopeBooksPageLoader: suspend (Long, Int) -> LibraryBooksPage,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onSeriesSelected: ((String, String?) -> Unit)?,
    onDownload: ((BookSummary) -> Unit)?,
    onCancelDownload: ((BookSummary) -> Unit)?,
    onClearFailedDownload: ((BookSummary) -> Unit)?,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    refreshToken: Long?,
    modifier: Modifier
) {
    val context = LocalContext.current
    var books by remember(state.serverUrl, state.profileId, collection.key, refreshToken) {
        mutableStateOf(emptyList<BookSummary>())
    }
    var total by remember(state.serverUrl, state.profileId, collection.key, refreshToken) {
        mutableIntStateOf(collection.bookCount ?: 0)
    }
    var nextPage by remember(state.serverUrl, state.profileId, collection.key, refreshToken) {
        mutableIntStateOf(0)
    }
    var requestedPage by remember(state.serverUrl, state.profileId, collection.key, refreshToken) {
        mutableIntStateOf(0)
    }
    var retryRevision by remember(state.serverUrl, state.profileId, collection.key, refreshToken) {
        mutableIntStateOf(0)
    }
    var isLoading by remember(state.serverUrl, state.profileId, collection.key, refreshToken) {
        mutableStateOf(false)
    }
    var isComplete by remember(state.serverUrl, state.profileId, collection.key, refreshToken) {
        mutableStateOf(false)
    }
    var loadError by remember(state.serverUrl, state.profileId, collection.key, refreshToken) {
        mutableStateOf<String?>(null)
    }
    var filter by remember(state.serverUrl, state.profileId, collection.key) {
        mutableStateOf(BookBrowseFilter())
    }
    var showFilter by remember(state.serverUrl, state.profileId, collection.key) {
        mutableStateOf(false)
    }

    LaunchedEffect(state.serverUrl, state.profileId, collection.key, refreshToken, requestedPage, retryRevision) {
        if (isComplete) return@LaunchedEffect
        isLoading = true
        loadError = null
        try {
            val result = when (collection.kind) {
                BookCollectionKind.COLLECTION ->
                    collectionBooksPageLoader(collection.id, requestedPage)
                BookCollectionKind.SMART_SCOPE -> {
                    val scopeId = collection.id.toLongOrNull()
                        ?: throw IllegalStateException("Invalid smart scope identifier.")
                    smartScopeBooksPageLoader(scopeId, requestedPage)
                }
            }
            books = (books + result.items).distinctBy { it.id }
            total = result.total ?: collection.bookCount ?: books.size
            nextPage = (result.page ?: requestedPage) + 1
            isComplete = result.isComplete || result.items.isEmpty()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            loadError = error.message ?: context.getString(R.string.browse_collection_load_failed)
        } finally {
            isLoading = false
        }
    }

    val visibleBooks = remember(books, filter) { filterAndSortLocalBooks(books, filter) }
    val visibleTotal = if (filter.isActive) visibleBooks.size else total
    Column(modifier = modifier.fillMaxSize().testTag("collection_books_screen")) {
        collection.description?.takeIf(String::isNotBlank)?.let { description ->
            Text(
                description,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        loadError?.let { message ->
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(message, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { retryRevision++ }) {
                    Text(stringResource(R.string.common_retry))
                }
            }
        }
        LibraryBooks(
            state = state.copy(
                books = visibleBooks,
                booksTotal = visibleTotal,
                booksSeriesTotal = null,
                isLoadingBooks = isLoading && books.isEmpty() && collection.bookCount != 0,
                isCatalogComplete = isComplete
            ),
            modifier = Modifier.weight(1f),
            coverLoader = coverLoader,
            onBookSelected = onBookSelected,
            onSeriesSelected = onSeriesSelected?.let { select ->
                { seriesKey ->
                    val seriesName = books.firstOrNull {
                        it.seriesId == seriesKey || it.seriesName == seriesKey
                    }?.seriesName ?: seriesKey.removePrefix("name:").takeIf {
                        seriesKey.startsWith("name:")
                    }
                    select(seriesKey, seriesName)
                }
            },
            titleOverride = collection.name,
            emptyMessage = stringResource(R.string.browse_collection_no_books),
            onMarkAsRead = onMarkAsRead,
            onMarkAsUnread = onMarkAsUnread,
            onMarkAsStatus = onMarkAsStatus,
            onDownload = onDownload,
            onCancelDownload = onCancelDownload,
            onClearFailedDownload = onClearFailedDownload,
            onDeleteLocalCopy = onDeleteLocalCopy,
            totalBooks = visibleTotal,
            loadingItemCount = collection.bookCount,
            filter = filter,
            onFilterClick = { showFilter = true },
            jumpRailEnabled = false,
            onLoadMore = if (isComplete) null else ({
                if (!isLoading) requestedPage = nextPage
            })
        )
    }
    if (showFilter) {
        BookFilterSheet(
            initial = filter,
            initialLocked = false,
            onDismiss = { showFilter = false },
            onApply = { nextFilter, _ ->
                filter = nextFilter
                showFilter = false
            }
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun PullToRefreshLayout(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit
) {
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = pullState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .testTag("pull_to_refresh_indicator")
            )
        }
    ) {
        content()
    }
}

@Composable
private fun HomeSeriesSectionScreen(
    section: HomeSection,
    books: List<BookSummary>,
    state: BrowserState,
    serverWide: Boolean,
    recentBooksPageLoader: suspend (String, HomeSection, Int) -> LibraryBooksPage,
    seriesCatalogLoader: suspend (SeriesCatalogFilter, Int) -> SeriesCatalogPage,
    modifier: Modifier,
    imageLoader: suspend (String) -> ByteArray?,
    onSeriesSelected: ((SeriesSummary) -> Unit)?
) {
    var sourceBooks by remember(books, section) { mutableStateOf(books) }
    var authoritativeSeries by remember(books, section, serverWide) {
        mutableStateOf<List<SeriesSummary>?>(null)
    }
    LaunchedEffect(books, section) {
        if (
            serverWide &&
            section in setOf(
                HomeSection.RECENTLY_ADDED_SERIES,
                HomeSection.RECENTLY_UPDATED_SERIES
            )
        ) {
            authoritativeSeries = runCatching {
                loadCompleteSeriesCatalog { page ->
                    seriesCatalogLoader(
                        if (section == HomeSection.RECENTLY_UPDATED_SERIES) {
                            SeriesCatalogFilter(
                                sort = SeriesSortOption.LAST_ADDED,
                                direction = SortDirection.DESCENDING,
                                homeSection = section
                            )
                        } else {
                            SeriesCatalogFilter(
                                sort = SeriesSortOption.LAST_ADDED,
                                direction = SortDirection.DESCENDING
                            )
                        },
                        page
                    )
                }.items
            }.getOrNull()
            return@LaunchedEffect
        }
        // The Home preview is built from the complete cached catalog. Replacing it
        // with page zero from each library made See all lose series in large libraries.
        if (section == HomeSection.RECENTLY_UPDATED_SERIES) {
            sourceBooks = homeSeriesSeeAllSourceBooks(section, books, emptyList())
            return@LaunchedEffect
        }
        val libraryIds = if (serverWide) {
            state.libraries.map { it.id }
        } else {
            listOfNotNull(state.selectedLibraryId)
        }
        val loadedBooks = libraryIds.flatMap { libraryId ->
            runCatching { recentBooksPageLoader(libraryId, section, 0).items }.getOrDefault(emptyList())
        }.distinctBy { it.id to it.fileId }
        sourceBooks = homeSeriesSeeAllSourceBooks(section, books, loadedBooks)
    }
    val preferBookOrbitImportSequence =
        section == HomeSection.RECENTLY_ADDED_SERIES && !state.homeShelves.isServerProvided
    val fallbackSeries = remember(sourceBooks, section, preferBookOrbitImportSequence) {
        homeSeriesSummaries(
            books = sourceBooks,
            useUpdatedAt = section == HomeSection.RECENTLY_UPDATED_SERIES,
            preferBookOrbitImportSequence = preferBookOrbitImportSequence
        )
    }
    val series = if (
        authoritativeSeries != null &&
        serverWide &&
        section == HomeSection.RECENTLY_ADDED_SERIES
    ) {
        homeSeriesPreview(
            series = authoritativeSeries!!,
            books = books,
            limit = Int.MAX_VALUE,
            preferBookOrbitImportSequence = preferBookOrbitImportSequence
        )
    } else {
        authoritativeSeries ?: fallbackSeries
    }
    val displaySeries = remember(series, books) {
        enrichSeriesCoverAspects(enrichSeriesAvailableFormats(series, books), books)
    }
    val gridState = rememberLazyGridState()
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = LocalLibraryCardSize.current.gridMinSize),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(CATALOG_GRID_PADDING),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (series.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                val sectionTitle = stringResource(section.titleRes)
                Text(
                    stringResource(R.string.browse_no_section_found, sectionTitle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        gridItems(displaySeries, key = { "home-series-${section.name}-${it.id}" }) { item ->
            val selectModifier = onSeriesSelected?.let { select ->
                Modifier.clickable { select(item) }
            } ?: Modifier
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("series_card_${item.id}")
                    .then(selectModifier),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                BookCardCoverSlot(
                    BookSummary(
                        libraryId = "",
                        id = item.id,
                        fileId = null,
                        title = item.name,
                        coverUrl = item.coverUrl,
                        coverAspectRatio = item.coverAspectRatio
                    ),
                    coverLoader = { imageLoader(item.coverUrl.orEmpty()) },
                    useBookAspectRatioForSlot = true
                )
                AvailableFormatsLabel(item.availableFormats, "series-format-label-${item.id}")
                Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (item.authors.isNotEmpty()) {
                    Text(item.authors.joinToString(), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    stringResource(R.string.browse_series_books_read, item.bookCount, item.readCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

internal fun homeSectionLibraryIds(
    serverWide: Boolean,
    libraries: List<LibrarySummary>,
    selectedLibraryId: String?
): List<String> = if (serverWide) {
    libraries.map { it.id }.ifEmpty { listOfNotNull(selectedLibraryId) }
} else {
    listOfNotNull(selectedLibraryId)
}

@Composable
internal fun HomeSectionScreen(
    section: HomeSection,
    books: List<BookSummary>,
    state: BrowserState,
    localOnDeckEnabled: Boolean = true,
    serverWide: Boolean,
    canEditReadingStatus: Boolean = true,
    recentBooksPageLoader: suspend (String, HomeSection, Int) -> LibraryBooksPage,
    modifier: Modifier,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onDownload: (BookSummary) -> Unit,
    onCancelDownload: (BookSummary) -> Unit,
    onClearFailedDownload: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    showToolbar: Boolean = true
) {
    val scopedServerShelves = homeFeedShelves(
        state.homeShelves,
        state.selectedLibraryId.takeUnless { serverWide }
    )
    val onDeckEnabled = state.homeShelfPreferences.effectiveOnDeckEnabled(
        localFallbackEnabled = localOnDeckEnabled,
        hasProviderOwnedShelves = scopedServerShelves.isServerProvided
    )
    val currentStatusBooks = homeSectionCurrentStatusBooks(state, serverWide)
    val localSectionBooks = remember(
        books,
        currentStatusBooks,
        section,
        onDeckEnabled,
        scopedServerShelves,
        serverWide,
        state,
        localOnDeckEnabled
    ) {
        if (serverWide && (section == HomeSection.ON_DECK || section == HomeSection.WANT_TO_READ)) {
            return@remember aggregateHomeReadingShelf(state, section, localOnDeckEnabled)
        }
        when (section) {
            HomeSection.CURRENTLY_READING -> currentlyReadingBooks(books, limit = null)
            HomeSection.ON_DECK -> when {
                !onDeckEnabled -> emptyList()
                scopedServerShelves.providesBooks(HomeSection.ON_DECK) ->
                    visibleProviderOnDeckBooks(
                        providerBooks = scopedServerShelves.booksBySection[HomeSection.ON_DECK].orEmpty(),
                        currentBooks = currentStatusBooks
                    )
                else -> generatedOnDeckBooks(books = books, enabled = true, limit = null)
            }
            HomeSection.WANT_TO_READ -> wantToReadBooks(books, limit = null)
            HomeSection.RECENTLY_ADDED_BOOKS -> books.sortedWith(
                compareByDescending<BookSummary> { it.addedAtMillis != null }
                    .thenByDescending { it.addedAtMillis ?: 0L }
            )
            HomeSection.RECENTLY_RELEASED_BOOKS -> emptyList()
            HomeSection.RECENTLY_READ -> recentlyReadBooks(books, limit = null)
            HomeSection.RECENTLY_ADDED_SERIES,
            HomeSection.RECENTLY_UPDATED_SERIES -> emptyList()
        }
    }
    var sectionBooks by remember(localSectionBooks, section) { mutableStateOf(localSectionBooks) }
    var nextPage by remember(books, section) { mutableStateOf(1) }
    var canLoadMore by remember(books, section) { mutableStateOf(false) }
    val loadMoreScope = rememberCoroutineScope()
    LaunchedEffect(books, section) {
        if (section in setOf(
                HomeSection.RECENTLY_ADDED_BOOKS,
                HomeSection.RECENTLY_UPDATED_SERIES,
                HomeSection.RECENTLY_READ
            )
        ) {
            val libraryIds = homeSectionLibraryIds(
                serverWide = serverWide,
                libraries = state.libraries,
                selectedLibraryId = state.selectedLibraryId
            )
            val loaded = loadCompleteRecentBooks(
                libraryIds = libraryIds,
                section = section,
                pageLoader = recentBooksPageLoader
            )
            canLoadMore = false
            nextPage = 1
            sectionBooks = when (section) {
                HomeSection.RECENTLY_ADDED_BOOKS -> loaded.sortedByDescending { it.addedAtMillis ?: 0L }
                HomeSection.RECENTLY_UPDATED_SERIES -> loaded.sortedByDescending { it.updatedAtMillis ?: 0L }
                else -> recentlyReadBooks(loaded, limit = null)
            }
        }
    }
    val sectionTitle = stringResource(section.titleRes)
    LibraryBooks(
        state = state.copy(
            books = sectionBooks,
            booksTotal = sectionBooks.size,
            booksSeriesTotal = null,
            isLoadingBooks = false
        ),
        modifier = modifier,
        coverLoader = coverLoader,
        onBookSelected = onBookSelected,
        titleOverride = sectionTitle,
        emptyMessage = stringResource(R.string.browse_no_section_books_found, sectionTitle),
        allowSeriesCollapse = false,
        totalBooks = sectionBooks.size,
        jumpRailEnabled = false,
        onMarkAsRead = onMarkAsRead.takeIf { canEditReadingStatus },
        onMarkAsUnread = onMarkAsUnread.takeIf { canEditReadingStatus },
        onMarkAsStatus = onMarkAsStatus.takeIf { canEditReadingStatus },
        onDownload = onDownload,
        onCancelDownload = onCancelDownload,
        onClearFailedDownload = onClearFailedDownload,
        onDeleteLocalCopy = onDeleteLocalCopy,
        onLoadMore = if (canLoadMore) {
            {
                loadMoreScope.launch {
                    val libraryIds = if (serverWide) {
            state.libraries.map { it.id }
        } else {
            listOfNotNull(state.selectedLibraryId)
        }
                    val pages = libraryIds.mapNotNull { libraryId ->
                        runCatching { recentBooksPageLoader(libraryId, section, nextPage) }.getOrNull()
                    }
                    val incoming = pages.flatMap { it.items }
                    sectionBooks = (sectionBooks + incoming).distinctBy { it.id to it.fileId }.let { loaded ->
                        when (section) {
                            HomeSection.RECENTLY_ADDED_BOOKS -> loaded.sortedByDescending { it.addedAtMillis ?: 0L }
                            HomeSection.RECENTLY_UPDATED_SERIES -> loaded.sortedByDescending { it.updatedAtMillis ?: 0L }
                            else -> recentlyReadBooks(loaded, limit = null)
                        }
                    }
                    canLoadMore = pages.any { page -> page.total == null || (page.page ?: nextPage) * (page.size ?: page.items.size) + page.items.size < page.total }
                    nextPage += 1
                }
            }
        } else null,
        showToolbar = showToolbar
    )
}

internal suspend fun loadCompleteRecentBooks(
    libraryIds: List<String>,
    section: HomeSection,
    pageLoader: suspend (String, HomeSection, Int) -> LibraryBooksPage
): List<BookSummary> {
    val loaded = buildList {
        libraryIds.forEach { libraryId ->
            var pageNumber = 0
            var pagesLoaded = 0
            while (pagesLoaded++ < 1_000) {
                val page = runCatching { pageLoader(libraryId, section, pageNumber) }.getOrNull() ?: break
                addAll(page.items)
                val currentPage = page.page ?: pageNumber
                val pageSize = page.size ?: page.items.size
                val hasMore = when {
                    page.items.isEmpty() -> false
                    page.total != null && pageSize > 0 ->
                        (currentPage * pageSize) + page.items.size < page.total
                    else -> pageSize > 0 && page.items.size >= pageSize
                }
                if (!hasMore) break
                pageNumber = currentPage + 1
            }
        }
    }
    return loaded.distinctBy { it.id to it.fileId }
}

@Composable
internal fun LibraryBrowseScreen(
    state: BrowserState,
    modifier: Modifier,
    onNavigateCatalogFeed: (List<CatalogNavigationTarget>) -> Unit = {},
    onNavigateCatalogBack: () -> Unit = {},
    libraryCatalogNavigationAvailable: Boolean = false,
    onLoadMoreLibraryBooks: () -> Unit = {},
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onSeriesSelected: ((String) -> Unit)?,
    onDownload: ((BookSummary) -> Unit)? = null,
    onDownloadSelected: ((List<BookSummary>) -> Unit)? = null,
    onCancelDownload: ((BookSummary) -> Unit)? = null,
    onClearFailedDownload: ((BookSummary) -> Unit)? = null,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onDeleteLocalCopies: ((List<BookSummary>) -> Unit)? = null,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)? = null,
    appPreferences: AppPreferences,
    onAppPreferencesChange: (AppPreferences) -> Unit,
    browseLibraryName: String,
    onDownloadLibrary: (() -> Unit)?,
    downloadLibraryEnabled: Boolean,
    onDeleteLibraryLocalCopies: (() -> Unit)?,
    deleteLibraryLocalCopiesEnabled: Boolean,
    headerContent: (@Composable () -> Unit)? = null
) {
    val libraryId = state.selectedLibraryId
    val persistenceKey = "library:${libraryId ?: "all"}"
    val lockedFilter = appPreferences.lockedBookFilters[persistenceKey]?.let(::bookBrowseFilterFromStorage)
    var filter by remember(libraryId, lockedFilter) { mutableStateOf(lockedFilter ?: BookBrowseFilter()) }
    var showFilter by rememberSaveable(libraryId) { mutableStateOf(false) }
    var showSort by rememberSaveable(libraryId) { mutableStateOf(false) }
    val books = remember(state.books, filter) { filterAndSortLocalBooks(state.books, filter) }
    val total = if (filter.isActive) books.size else state.booksTotal ?: books.size
    val seriesTotal = state.booksSeriesTotal.takeUnless { filter.isActive }
    val catalogRoot = if (libraryId != null) {
        CatalogNavigationTarget(state.catalogRootTargetId ?: libraryId, stringResource(R.string.browse_catalog_root))
    } else {
        null
    }
    val directoryRows = remember(
        catalogRoot,
        state.catalogNavigationEntries,
        state.catalogNavigationEntriesByTargetId,
        state.catalogNavigationStack
    ) {
        catalogRoot?.let { root ->
            buildCatalogDirectoryRows(
                root = root,
                rootEntries = state.catalogNavigationEntries,
                entriesByTargetId = state.catalogNavigationEntriesByTargetId,
                activePath = state.catalogNavigationStack
            )
        }.orEmpty()
    }
    val directoryPresentation = catalogDirectoryPresentation(
        hasBooks = state.books.isNotEmpty(),
        hasFolders = directoryRows.isNotEmpty(),
        available = catalogRoot != null && libraryCatalogNavigationAvailable
    )

    LibraryBooks(
        state = state.copy(
            books = books,
            booksTotal = total,
            booksSeriesTotal = seriesTotal,
            isLoadingBooks = state.isLoadingBooks && books.isEmpty()
        ),
        modifier = modifier,
        coverLoader = coverLoader,
        onBookSelected = onBookSelected,
        onSeriesSelected = onSeriesSelected,
        titleOverride = state.catalogFeedTitle?.takeIf(String::isNotBlank),
        onDownload = onDownload,
        onDownloadSelected = onDownloadSelected,
        onCancelDownload = onCancelDownload,
        onClearFailedDownload = onClearFailedDownload,
        onDeleteLocalCopy = onDeleteLocalCopy,
        onDeleteLocalCopies = onDeleteLocalCopies,
        onMarkAsRead = onMarkAsRead,
        onMarkAsUnread = onMarkAsUnread,
        onMarkAsStatus = onMarkAsStatus,
        totalBooks = total,
        loadingItemCount = state.booksTotal.takeUnless { filter.isActive },
        totalSeries = seriesTotal,
        filter = filter,
        browseLibraryName = browseLibraryName,
        onDownloadLibrary = onDownloadLibrary,
        downloadLibraryEnabled = downloadLibraryEnabled,
        onDeleteLibraryLocalCopies = onDeleteLibraryLocalCopies,
        deleteLibraryLocalCopiesEnabled = deleteLibraryLocalCopiesEnabled,
        jumpRailEnabled = state.isCatalogComplete,
        onLoadMore = onLoadMoreLibraryBooks.takeIf { !state.isCatalogComplete },
        serverJumpBuckets = state.libraryJumpBuckets.takeIf { filter == BookBrowseFilter() }.orEmpty(),
        onFilterClick = {
            showSort = false
            showFilter = true
        },
        onSortClick = {
            showFilter = false
            showSort = true
        },
        headerContent = {
            if (!state.isCatalogComplete && !state.isCatalogSyncing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CATALOG_GRID_PADDING, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.browse_incremental_catalog_available),
                        modifier = Modifier.weight(1f).testTag("incremental_catalog_available"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = onLoadMoreLibraryBooks,
                        modifier = Modifier.testTag("library-load-more"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(stringResource(R.string.browse_load_more))
                    }
                }
            }
            if (catalogRoot != null && libraryCatalogNavigationAvailable) {
                CatalogDirectoryBreadcrumb(
                    root = catalogRoot,
                    activePath = state.catalogNavigationStack,
                    onNavigate = onNavigateCatalogFeed
                )
                if (directoryPresentation == CatalogDirectoryPresentation.COLLAPSIBLE_SECTION) {
                    CatalogDirectorySection(
                        root = catalogRoot,
                        rows = directoryRows,
                        activePath = state.catalogNavigationStack,
                        onNavigate = onNavigateCatalogFeed,
                        onNavigateBack = onNavigateCatalogBack
                    )
                }
            }
            headerContent?.invoke()
        },
        emptyContent = if (directoryPresentation == CatalogDirectoryPresentation.MAIN_CONTENT) {
            {
                CatalogDirectoryList(
                    rows = directoryRows,
                    activePath = state.catalogNavigationStack,
                    onNavigate = onNavigateCatalogFeed,
                    onNavigateBack = onNavigateCatalogBack,
                    isCatalogSyncing = state.isCatalogSyncing,
                    isCatalogComplete = state.isCatalogComplete
                )
            }
        } else {
            null
        }
    )
    if (showFilter) {
        BookFilterSheet(
            initial = filter,
            initialLocked = appPreferences.lockedBookFilters.containsKey(persistenceKey),
            onDismiss = { showFilter = false },
            onApply = { nextFilter, locked ->
                val nextFilters = appPreferences.lockedBookFilters.toMutableMap().apply {
                    if (locked) put(persistenceKey, nextFilter.toStorageValue()) else remove(persistenceKey)
                }
                onAppPreferencesChange(appPreferences.copy(lockedBookFilters = nextFilters))
                filter = nextFilter
                showFilter = false
            }
        )
    }
    if (showSort) {
        BookFilterSheet(
            initial = filter,
            initialLocked = appPreferences.lockedBookFilters.containsKey(persistenceKey),
            mode = BookFilterSheetMode.SORT,
            onDismiss = { showSort = false },
            onApply = { nextFilter, locked ->
                val nextFilters = appPreferences.lockedBookFilters.toMutableMap().apply {
                    if (locked) put(persistenceKey, nextFilter.toStorageValue()) else remove(persistenceKey)
                }
                onAppPreferencesChange(appPreferences.copy(lockedBookFilters = nextFilters))
                filter = nextFilter
                showSort = false
            }
        )
    }
}

@Composable
private fun GenreBooksScreen(
    genre: String,
    state: BrowserState,
    modifier: Modifier,
    loader: suspend (String, Int, BookBrowseFilter) -> LibraryBooksPage,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onDownload: ((BookSummary) -> Unit)? = null,
    onCancelDownload: ((BookSummary) -> Unit)? = null,
    onClearFailedDownload: ((BookSummary) -> Unit)? = null,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?
) {
    val context = LocalContext.current
    val libraryId = state.selectedLibraryId
    var loadError by remember(libraryId, genre) { mutableStateOf<String?>(null) }
    val books by produceState<List<BookSummary>?>(initialValue = null, libraryId, genre) {
        loadError = null
        if (libraryId == null) {
            value = emptyList()
            loadError = context.getString(R.string.browse_select_library_for_genre)
            return@produceState
        }
        try {
            val pages = loadCompleteLibraryPages { page ->
                loader(libraryId, page, BookBrowseFilter(genre = genre))
            }
            value = mergeLibraryBooks(pages)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            value = emptyList()
            loadError = error.message
                ?: context.getString(R.string.browse_genre_load_failed)
        }
    }
    val filteredBooks = books.orEmpty()
    LibraryBooks(
        state = state.copy(
            books = filteredBooks,
            booksTotal = filteredBooks.size,
            booksSeriesTotal = null,
            isLoadingBooks = books == null,
            message = loadError
        ),
        modifier = modifier,
        coverLoader = coverLoader,
        onBookSelected = onBookSelected,
        onDownload = onDownload,
        onCancelDownload = onCancelDownload,
        onClearFailedDownload = onClearFailedDownload,
        onDeleteLocalCopy = onDeleteLocalCopy,
        titleOverride = genre,
        emptyMessage = stringResource(R.string.browse_genre_no_books, genre),
        allowSeriesCollapse = false,
        totalBooks = filteredBooks.size,
        filter = BookBrowseFilter(genre = genre),
        jumpRailEnabled = false,
        onMarkAsRead = onMarkAsRead,
        onMarkAsUnread = onMarkAsUnread,
        onMarkAsStatus = onMarkAsStatus
    )
}

@Composable
private fun LibraryBooks(
    state: BrowserState,
    modifier: Modifier,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onSeriesSelected: ((String) -> Unit)? = null,
    titleOverride: String? = null,
    emptyMessage: String? = null,
    allowSeriesCollapse: Boolean = true,
    totalBooks: Int? = null,
    loadingItemCount: Int? = null,
    totalSeries: Int? = null,
    filter: BookBrowseFilter? = null,
    browseLibraryName: String? = null,
    onDownloadLibrary: (() -> Unit)? = null,
    downloadLibraryEnabled: Boolean = true,
    onDeleteLibraryLocalCopies: (() -> Unit)? = null,
    deleteLibraryLocalCopiesEnabled: Boolean = true,
    jumpRailEnabled: Boolean = true,
    serverJumpBuckets: List<LibraryJumpBucket> = emptyList(),
    onFilterClick: (() -> Unit)? = null,
    onSortClick: (() -> Unit)? = null,
    onMarkAsRead: ((BookSummary) -> Unit)? = null,
    onMarkAsUnread: ((BookSummary) -> Unit)? = null,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)? = null,
    onDownload: ((BookSummary) -> Unit)? = null,
    onDownloadSelected: ((List<BookSummary>) -> Unit)? = null,
    onCancelDownload: ((BookSummary) -> Unit)? = null,
    onClearFailedDownload: ((BookSummary) -> Unit)? = null,
    onDeleteLocalCopy: ((BookSummary) -> Unit)? = null,
    onLoadMore: (() -> Unit)? = null,
    confirmDeleteLocalCopy: Boolean = true,
    onDeleteLocalCopies: ((List<BookSummary>) -> Unit)? = null,
    headerContent: (@Composable () -> Unit)? = null,
    emptyContent: (@Composable () -> Unit)? = null,
    showToolbar: Boolean = true
) {
    val title = titleOverride
        ?: state.libraries.firstOrNull { it.id == state.selectedLibraryId }?.name
        ?: stringResource(R.string.browse_library)
    val resolvedEmptyMessage = emptyMessage ?: stringResource(R.string.browse_no_books)
    var seriesCollapsed by rememberSaveable(title) { mutableStateOf(false) }
    var selectedBookIds by remember(title) { mutableStateOf<Set<String>>(emptySet()) }
    var pendingLocalDeletes by remember(title) { mutableStateOf<List<BookSummary>?>(null) }
    val selectedBooks = remember(state.books, selectedBookIds) {
        if (selectedBookIds.isEmpty()) {
            emptyList()
        } else {
            state.books.filter { it.id in selectedBookIds }
        }
    }
    LaunchedEffect(state.books, selectedBookIds.isEmpty()) {
        if (selectedBookIds.isNotEmpty()) {
            selectedBookIds = selectedBookIds.intersect(state.books.mapTo(mutableSetOf()) { it.id })
        }
    }
    val seriesKeys = remember(state.books, allowSeriesCollapse) {
        if (allowSeriesCollapse) {
            state.books
                .mapNotNull { it.seriesId ?: it.seriesName }
                .filter { it.isNotBlank() }
                .distinct()
        } else {
            emptyList()
        }
    }
    val seriesCount = librarySeriesCount(
        totalBooks = totalBooks,
        loadedBookCount = state.books.size,
        serverSeriesTotal = totalSeries,
        loadedSeriesCount = seriesKeys.size
    )
    val displayedBooks: List<Pair<BookSummary, String?>> = remember(
        state.books,
        allowSeriesCollapse,
        seriesCollapsed
    ) {
        if (allowSeriesCollapse && seriesCollapsed) {
            collapsedLibraryBooks(state.books)
        } else {
            state.books.map { Pair(it, null) }
        }
    }
    val seriesBookCounts = remember(state.books, allowSeriesCollapse) {
        if (allowSeriesCollapse) {
            collapsedSeriesBookCounts(state.books)
        } else {
            emptyMap()
        }
    }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val navigationMotionDisabled = LocalNavigationMotionDisabled.current
    var pendingAnchor by remember(title) { mutableStateOf<LibraryGridAnchor?>(null) }
    val jumpSort = filter?.sort ?: BookSortOption.SERVER_DEFAULT
    val jumpTargets = remember(
        displayedBooks,
        jumpRailEnabled,
        seriesCollapsed,
        serverJumpBuckets,
        filter
    ) {
        if (
            !jumpRailEnabled ||
            jumpSort !in setOf(BookSortOption.SERVER_DEFAULT, BookSortOption.TITLE, BookSortOption.AUTHOR)
        ) {
            emptyList()
        } else if (!seriesCollapsed && filter == BookBrowseFilter() && serverJumpBuckets.isNotEmpty()) {
            buildServerLibraryJumpTargets(
                buckets = serverJumpBuckets,
                itemCount = displayedBooks.size,
                displayedBooks = displayedBooks
            )
        } else {
            buildLibraryJumpTargets(
                displayedBooks = displayedBooks,
                sort = jumpSort,
                direction = filter?.direction ?: SortDirection.ASCENDING
            )
        }
    }

    LaunchedEffect(seriesCollapsed, displayedBooks) {
        val anchor = pendingAnchor ?: return@LaunchedEffect
        val targetIndex = displayedBooks.indexOfFirst { (book, seriesKey) ->
            book.id == anchor.bookId ||
                (anchor.seriesKey != null &&
                    (seriesKey == anchor.seriesKey ||
                        book.seriesId == anchor.seriesKey ||
                        book.seriesName == anchor.seriesKey))
        }
        if (targetIndex >= 0) {
            if (navigationMotionDisabled) {
                gridState.scrollToItem(targetIndex)
            } else {
                gridState.animateScrollToItem(targetIndex)
            }
        }
        pendingAnchor = null
    }

    val hasJumpRail = jumpTargets.isNotEmpty()
    Column(modifier = modifier.fillMaxSize()) {
        if (showToolbar) {
            LibraryBooksToolbar(
                selectedBooks = selectedBooks,
                onSelectAll = { selectedBookIds = state.books.mapTo(linkedSetOf()) { it.id } },
                onMarkAsRead = onMarkAsRead,
                onMarkAsUnread = onMarkAsUnread,
                onMarkAsStatus = onMarkAsStatus,
                onDownloadSelected = onDownloadSelected,
                onDeleteLocalCopies = onDeleteLocalCopies?.let { deleteCopies ->
                    { books ->
                        deleteCopies(books)
                        selectedBookIds = emptySet()
                    }
                },
                onClearSelection = { selectedBookIds = emptySet() },
                bookCount = totalBooks ?: state.books.size,
                seriesCount = seriesCount,
                filter = filter,
                onFilterClick = onFilterClick,
                showSeriesCollapse = allowSeriesCollapse && seriesKeys.isNotEmpty(),
                seriesCollapsed = seriesCollapsed,
                browseLibraryName = browseLibraryName,
                onDownloadLibrary = onDownloadLibrary,
                downloadLibraryEnabled = downloadLibraryEnabled,
                onDeleteLibraryLocalCopies = onDeleteLibraryLocalCopies,
                deleteLibraryLocalCopiesEnabled = deleteLibraryLocalCopiesEnabled,
                onToggleSeriesCollapse = {
                    val anchor = displayedBooks.getOrNull(gridState.firstVisibleItemIndex)
                    pendingAnchor = anchor?.let { (book, seriesKey) ->
                        LibraryGridAnchor(
                            bookId = book.id,
                            seriesKey = seriesKey ?: book.seriesId ?: book.seriesName
                        )
                    }
                    seriesCollapsed = !seriesCollapsed
                },
                onSortClick = onSortClick
            )
        }
        headerContent?.invoke()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
        if (emptyContent != null && !state.isLoadingBooks && state.books.isEmpty()) {
            emptyContent()
        } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val cardWidth = libraryBookCardWidth(LocalLibraryCardSize.current)
        val gridEndPadding = catalogGridEndPadding(hasJumpRail)
        val availableGridWidth = (maxWidth - CATALOG_GRID_PADDING - gridEndPadding)
            .coerceAtLeast(0.dp)
        val columnCount = libraryGridColumnCount(
            availableWidth = availableGridWidth,
            cardWidth = cardWidth,
            spacing = 12.dp
        )
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columnCount),
            modifier = Modifier.fillMaxSize().testTag("library_books_grid"),
            contentPadding = PaddingValues(
                start = CATALOG_GRID_PADDING,
                top = if (browseLibraryName != null) 10.dp else CATALOG_GRID_PADDING,
                end = gridEndPadding,
                bottom = CATALOG_GRID_PADDING
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
        val showLoading = state.isLoadingBooks && state.books.isEmpty() && loadingItemCount != 0
        if (showLoading) {
            val exactCount = loadingItemCount?.takeIf { it > 0 }
            if (exactCount != null) {
                items(exactCount, key = { "library-book-skeleton-$it" }) {
                    SeriesCatalogSkeletonCard(
                        modifier = Modifier.testTag("library_book_skeleton_$it")
                    )
                }
            } else {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    CatalogLoadingPlaceholder(
                        modifier = Modifier.fillMaxWidth().height(140.dp)
                    )
                }
            }
        }
        if (state.isCatalogSyncing) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                LoadingFeedRow(
                    if (state.isCatalogComplete) {
                        stringResource(R.string.browse_updating_cached_catalog)
                    } else {
                        stringResource(R.string.browse_loading_books)
                    }
                )
            }
        }
        if (!showLoading && state.books.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(resolvedEmptyMessage, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        gridItems(
            displayedBooks,
            key = { (book, seriesKey) -> localBookItemKey(book, seriesKey) },
            contentType = { (_, seriesKey) -> if (seriesKey == null) "library-book" else "library-series" }
        ) { (book, seriesKey) ->
            BookPosterCard(
                book = book,
                coverLoader = coverLoader,
                displayTitle = if (seriesKey != null) {
                    book.seriesName ?: stringResource(R.string.browse_series)
                } else {
                    book.title
                },
                supportingText = seriesKey?.let { key ->
                    seriesBookCountLabel(seriesBookCounts[key] ?: 1)
                },
                onMarkAsRead = if (seriesKey == null && !state.isOfflineSnapshot) {
                    onMarkAsRead?.let { mark -> { mark(book) } }
                } else null,
                onMarkAsUnread = if (seriesKey == null && !state.isOfflineSnapshot) {
                    onMarkAsUnread?.let { mark -> { mark(book) } }
                } else null,
                onMarkAsStatus = if (seriesKey == null && !state.isOfflineSnapshot) {
                    onMarkAsStatus?.let { mark -> { statusBook, status -> mark(statusBook, status) } }
                } else null,
                downloadState = state.cardDownloadState(book),
                onDownload = onDownload?.let { download -> { download(book) } },
                onCancelDownload = onCancelDownload?.let { cancel -> { cancel(book) } },
                onClearFailedDownload = onClearFailedDownload?.let { clear -> { clear(book) } },
                onDeleteLocalCopy = onDeleteLocalCopy?.let { delete -> { delete(book) } },
                cardWidth = cardWidth,
                isSelected = book.id in selectedBookIds,
                onToggleSelection = if (seriesKey == null && !state.isOfflineSnapshot) {
                    { selectedBookIds = if (book.id in selectedBookIds) selectedBookIds - book.id else selectedBookIds + book.id }
                } else null,
                useBookAspectRatioForSlot = true,
                onClick = {
                    if (selectedBookIds.isNotEmpty() && seriesKey == null) {
                        selectedBookIds = if (book.id in selectedBookIds) {
                            selectedBookIds - book.id
                        } else {
                            selectedBookIds + book.id
                        }
                    } else if (seriesKey != null && onSeriesSelected != null) {
                        onSeriesSelected(seriesKey)
                    } else {
                        onBookSelected(book)
                    }
                }
            )
        }
        }
        if (hasJumpRail) {
            LibraryJumpRail(
                targets = jumpTargets,
                direction = filter?.direction ?: SortDirection.ASCENDING,
                activeLabel = activeCatalogJumpLabel(
                    gridState.firstVisibleItemIndex,
                    jumpTargets,
                    displayedBooks.getOrNull(gridState.firstVisibleItemIndex)?.let { (book, seriesKey) ->
                        libraryJumpLabel(
                            libraryJumpValue(book, seriesKey, jumpSort),
                            book.language
                        )
                    }
                ),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp, bottom = 12.dp),
                onJump = { index ->
                    scope.launch {
                        if (navigationMotionDisabled) {
                            gridState.scrollToItem(index)
                        } else {
                            gridState.animateScrollToItem(index)
                        }
                    }
                }
            )
        }
        }
        }
        }
    }
    onLoadMore?.takeIf { headerContent == null }?.let { loadMore ->
        OutlinedButton(
            onClick = loadMore,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CATALOG_GRID_PADDING)
                .testTag("library-load-more"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) { Text(stringResource(R.string.browse_load_more)) }
    }
    pendingLocalDeletes?.let { books ->
        AlertDialog(
            onDismissRequest = { pendingLocalDeletes = null },
            title = {
                Text(
                    if (books.size == 1) {
                        stringResource(R.string.browse_delete_local_copy_title)
                    } else {
                        stringResource(R.string.browse_delete_local_copies_title, books.size)
                    }
                )
            },
            text = {
                Text(
                    if (books.size == 1) {
                        stringResource(R.string.browse_delete_file_full_message)
                    } else {
                        stringResource(R.string.browse_delete_files_full_message)
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingLocalDeletes = null
                        onDeleteLocalCopies?.invoke(books)
                        selectedBookIds = emptySet()
                    },
                    modifier = Modifier.testTag("confirm-delete-local-copies")
                ) { Text(stringResource(R.string.browse_delete_local)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingLocalDeletes = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}

@Composable
private fun BookSelectionToolbar(
    selectedBooks: List<BookSummary>,
    onSelectAll: () -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    onMarkAsRead: ((BookSummary) -> Unit)?,
    onMarkAsUnread: ((BookSummary) -> Unit)?,
    onDownloadSelected: ((List<BookSummary>) -> Unit)?,
    onDeleteLocalCopies: ((List<BookSummary>) -> Unit)?,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedBooks.isEmpty()) return
    var showStatusMenu by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.browse_selected_count, selectedBooks.size),
            style = MaterialTheme.typography.titleMedium
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)
        ) {
            IconButton(
                onClick = onSelectAll,
                modifier = Modifier.testTag("selection-select-all")
            ) { Icon(Icons.Default.SelectAll, contentDescription = stringResource(R.string.browse_select_all)) }
            if (onMarkAsStatus != null) {
                Box {
                    IconButton(
                        onClick = { showStatusMenu = true },
                        modifier = Modifier.testTag("selection-mark-as")
                    ) { Icon(Icons.Default.DoneAll, contentDescription = stringResource(R.string.browse_mark_as)) }
                    BookDetailReadingStatusMenu(
                        expanded = showStatusMenu,
                        currentStatus = null,
                        onDismissRequest = { showStatusMenu = false },
                        onStatusSelected = { status ->
                            selectedBooks.forEach { onMarkAsStatus(it, status) }
                            showStatusMenu = false
                            onClearSelection()
                        }
                    )
                }
            } else {
                onMarkAsRead?.let { mark ->
                    IconButton(onClick = { selectedBooks.forEach(mark); onClearSelection() }, modifier = Modifier.testTag("selection-mark-read")) {
                        Icon(Icons.Default.CheckCircle, contentDescription = stringResource(R.string.browse_mark_read))
                    }
                }
                onMarkAsUnread?.let { mark ->
                    IconButton(onClick = { selectedBooks.forEach(mark); onClearSelection() }, modifier = Modifier.testTag("selection-mark-unread")) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.browse_mark_unread))
                    }
                }
            }
            onDownloadSelected?.let { download ->
                IconButton(onClick = { download(selectedBooks) }, modifier = Modifier.testTag("selection-download-local")) {
                    Icon(Icons.Default.DownloadForOffline, contentDescription = stringResource(R.string.browse_download_local))
                }
            }
            onDeleteLocalCopies?.let { delete ->
                IconButton(onClick = { delete(selectedBooks) }, modifier = Modifier.testTag("selection-delete-local")) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.browse_delete_local))
                }
            }
            IconButton(onClick = onClearSelection, modifier = Modifier.testTag("selection-clear")) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.browse_clear_selection))
            }
        }
    }
}

@Composable
internal fun LibraryBooksToolbar(
    selectedBooks: List<BookSummary>,
    onSelectAll: () -> Unit = {},
    onMarkAsRead: ((BookSummary) -> Unit)?,
    onMarkAsUnread: ((BookSummary) -> Unit)?,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)? = null,
    onDownloadSelected: ((List<BookSummary>) -> Unit)? = null,
    onDeleteLocalCopies: ((List<BookSummary>) -> Unit)?,
    onClearSelection: () -> Unit,
    bookCount: Int,
    seriesCount: Int?,
    filter: BookBrowseFilter?,
    onFilterClick: (() -> Unit)?,
    onSortClick: (() -> Unit)?,
    showSeriesCollapse: Boolean,
    seriesCollapsed: Boolean,
    browseLibraryName: String?,
    onDownloadLibrary: (() -> Unit)?,
    downloadLibraryEnabled: Boolean,
    onDeleteLibraryLocalCopies: (() -> Unit)?,
    deleteLibraryLocalCopiesEnabled: Boolean,
    onToggleSeriesCollapse: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_books_toolbar")
            .padding(
                start = CATALOG_GRID_PADDING,
                top = if (browseLibraryName != null && selectedBooks.isEmpty()) 8.dp else CATALOG_GRID_PADDING,
                end = CATALOG_GRID_PADDING
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (selectedBooks.isNotEmpty()) {
            BookSelectionToolbar(
                selectedBooks = selectedBooks,
                onSelectAll = onSelectAll,
                onMarkAsStatus = onMarkAsStatus,
                onMarkAsRead = onMarkAsRead,
                onMarkAsUnread = onMarkAsUnread,
                onDownloadSelected = onDownloadSelected,
                onDeleteLocalCopies = onDeleteLocalCopies,
                onClearSelection = onClearSelection
            )
        } else if (browseLibraryName != null) {
            LibraryBrowseHeadingRow(
                libraryName = browseLibraryName,
                filterActive = filter?.let(::bookFilterCriteriaActive) == true,
                onFilterClick = onFilterClick,
                onSortClick = onSortClick,
                onDownloadLibrary = onDownloadLibrary,
                downloadLibraryEnabled = downloadLibraryEnabled,
                showSeriesCollapse = showSeriesCollapse,
                seriesCollapsed = seriesCollapsed,
                onToggleSeriesCollapse = onToggleSeriesCollapse,
                onDeleteLibraryLocalCopies = onDeleteLibraryLocalCopies,
                deleteLibraryLocalCopiesEnabled = deleteLibraryLocalCopiesEnabled
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LibraryBooksCount(
                    bookCount = bookCount,
                    seriesCount = seriesCount,
                    modifier = Modifier.weight(1f)
                )
                LibraryBooksFilterAndCollapse(
                    filterActive = filter?.let(::bookFilterCriteriaActive) == true,
                    onFilterClick = onFilterClick,
                    sortActive = filter?.let { it.sort != BookSortOption.SERVER_DEFAULT || it.direction != SortDirection.ASCENDING } == true,
                    onSortClick = onSortClick,
                    showSeriesCollapse = showSeriesCollapse,
                    seriesCollapsed = seriesCollapsed,
                    onToggleSeriesCollapse = onToggleSeriesCollapse
                )
            }
        }
    }
}

@Composable
internal fun LibraryBrowseHeadingRow(
    libraryName: String,
    filterActive: Boolean,
    onFilterClick: (() -> Unit)?,
    onSortClick: (() -> Unit)?,
    onDownloadLibrary: (() -> Unit)?,
    downloadLibraryEnabled: Boolean,
    showSeriesCollapse: Boolean,
    seriesCollapsed: Boolean,
    onToggleSeriesCollapse: () -> Unit,
    onDeleteLibraryLocalCopies: (() -> Unit)?,
    deleteLibraryLocalCopiesEnabled: Boolean
) {
    val template = stringResource(R.string.browse_all_books_in_library, libraryName)
    val libraryNameColor = MaterialTheme.colorScheme.onSurface
    val heading = buildAnnotatedString {
        append(template)
        val start = template.indexOf(libraryName)
        if (start >= 0) {
            addStyle(
                SpanStyle(
                    color = libraryNameColor,
                    fontWeight = FontWeight.Bold
                ),
                start,
                start + libraryName.length
            )
        }
    }
    var overflowExpanded by remember { mutableStateOf(false) }
    val filterDescription = stringResource(if (filterActive) R.string.browse_filter_active else R.string.browse_filter)
    val sortDescription = stringResource(R.string.browse_sort)
    val moreActionsDescription = stringResource(R.string.browse_more_actions)
    val filterLabel = stringResource(R.string.browse_filter)
    val sortLabel = stringResource(R.string.browse_sort)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("library_browse_heading_row")
    ) {
        val headingWidth = textMeasurer.measure(heading, style = MaterialTheme.typography.titleLarge).size.width
        val textButtonHorizontalPadding = with(density) { 24.dp.toPx() }
        val textButtonMinWidth = with(density) { 64.dp.toPx() }
        val filterButtonWidth = if (onFilterClick != null) {
            maxOf(
                textButtonMinWidth,
                textMeasurer.measure(filterLabel, style = MaterialTheme.typography.labelLarge).size.width + textButtonHorizontalPadding
            )
        } else {
            0f
        }
        val sortButtonWidth = if (onSortClick != null) {
            maxOf(
                textButtonMinWidth,
                textMeasurer.measure(sortLabel, style = MaterialTheme.typography.labelLarge).size.width + textButtonHorizontalPadding
            )
        } else {
            0f
        }
        val actionCount = 1 + (if (onFilterClick != null) 1 else 0) + (if (onSortClick != null) 1 else 0)
        val requiredWidth = headingWidth + filterButtonWidth + sortButtonWidth +
            with(density) { 48.dp.toPx() + 4.dp.toPx() * actionCount }
        val showFilterSortLabels = with(density) { maxWidth.toPx() } >= requiredWidth
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = heading,
                modifier = Modifier
                    .weight(1f)
                    .testTag("library_browse_heading"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onFilterClick != null) {
                    val modifier = Modifier.testTag("library-filter")
                        .semantics { contentDescription = filterDescription }
                    if (showFilterSortLabels) {
                        TextButton(onClick = onFilterClick, modifier = modifier) {
                            Text(stringResource(R.string.browse_filter))
                        }
                    } else {
                        IconButton(onClick = onFilterClick, modifier = modifier) {
                            Icon(
                                Icons.Default.FilterList,
                                contentDescription = null,
                                modifier = Modifier.testTag("library-filter-icon"),
                                tint = if (filterActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                if (onSortClick != null) {
                    val modifier = Modifier.testTag("library-sort")
                        .semantics { contentDescription = sortDescription }
                    if (showFilterSortLabels) {
                        TextButton(onClick = onSortClick, modifier = modifier) {
                            Text(stringResource(R.string.browse_sort))
                        }
                    } else {
                        IconButton(onClick = onSortClick, modifier = modifier) {
                            Icon(
                                Icons.AutoMirrored.Filled.Sort,
                                contentDescription = null,
                                modifier = Modifier.testTag("library-sort-icon")
                            )
                        }
                    }
                }
                Box {
                    IconButton(
                        onClick = { overflowExpanded = true },
                        modifier = Modifier.testTag("library-browse-overflow")
                            .semantics { contentDescription = moreActionsDescription }
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false },
                        modifier = Modifier.testTag("library-browse-overflow-menu")
                    ) {
                        if (onDownloadLibrary != null) DropdownMenuItem(
                            text = { Text(stringResource(R.string.browse_download_library)) },
                            enabled = downloadLibraryEnabled,
                            onClick = { overflowExpanded = false; onDownloadLibrary() },
                            modifier = Modifier.testTag("download-library")
                        )
                        if (showSeriesCollapse) {
                            val label = stringResource(if (seriesCollapsed) R.string.browse_expand_series else R.string.browse_collapse_series)
                            DropdownMenuItem(text = { Text(label) }, onClick = { overflowExpanded = false; onToggleSeriesCollapse() }, modifier = Modifier.testTag("library-collapse-series"))
                        }
                        if (onDeleteLibraryLocalCopies != null) DropdownMenuItem(
                            text = { Text(stringResource(R.string.browse_delete_local_books)) },
                            enabled = deleteLibraryLocalCopiesEnabled,
                            onClick = { overflowExpanded = false; onDeleteLibraryLocalCopies() },
                            modifier = Modifier.testTag("delete-library-local-copies")
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LibraryTabsAndCountRow(
    selected: LibraryTab,
    bookCount: Int,
    seriesCount: Int?,
    onSelected: (LibraryTab) -> Unit,
    pagePosition: (() -> Float)? = null,
    modifier: Modifier = Modifier
) {
    val tabs = LibraryTab.values().toList()
    val countModifier = Modifier.testTag("library_tab_count")
    val countLabel = libraryBooksCountLabel(bookCount, seriesCount)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val tabLabels = tabs.map { tab -> stringResource(tab.labelRes) }
    val tabsWidth = tabLabels.sumOf { label ->
        textMeasurer.measure(label, style = MaterialTheme.typography.titleMedium).size.width.toDouble()
    }.toFloat() + with(density) {
        32.dp.toPx() + 24.dp.toPx() * (tabs.size - 1)
    }
    val countWidth = textMeasurer.measure(
        countLabel,
        style = MaterialTheme.typography.bodyLarge
    ).size.width + with(density) { 24.dp.toPx() }
    val requiredInlineWidth = tabsWidth + countWidth + with(density) { 8.dp.toPx() }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (with(density) { maxWidth.toPx() } >= requiredInlineWidth) {
            OrbitTextTabs(
                tabs = tabs,
                selected = selected,
                labelRes = { it.labelRes },
                testTagPrefix = "library",
                onSelected = onSelected,
                pagePosition = pagePosition,
                trailingContent = {
                    LibraryBooksCount(
                        bookCount = bookCount,
                        seriesCount = seriesCount,
                        modifier = countModifier
                    )
                }
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                OrbitTextTabs(
                    tabs = tabs,
                    selected = selected,
                    labelRes = { it.labelRes },
                    testTagPrefix = "library",
                    onSelected = onSelected,
                    pagePosition = pagePosition
                )
                LibraryBooksCount(
                    bookCount = bookCount,
                    seriesCount = seriesCount,
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = CATALOG_GRID_PADDING)
                        .testTag("library_tab_count")
                )
            }
        }
    }
}

@Composable
private fun LibraryBooksCount(
    bookCount: Int,
    seriesCount: Int?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = libraryBooksCountLabel(bookCount, seriesCount),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun libraryBooksCountLabel(bookCount: Int, seriesCount: Int?): String = when {
    seriesCount != null && seriesCount > 0 -> stringResource(
        R.string.browse_books_and_series_count,
        bookCount,
        seriesCount
    )
    bookCount == 1 -> stringResource(R.string.browse_book_count_one, bookCount)
    else -> stringResource(R.string.browse_books_count, bookCount)
}

@Composable
private fun LibraryBooksFilterAndCollapse(
    filterActive: Boolean,
    onFilterClick: (() -> Unit)?,
    sortActive: Boolean,
    onSortClick: (() -> Unit)?,
    showSeriesCollapse: Boolean,
    seriesCollapsed: Boolean,
    onToggleSeriesCollapse: () -> Unit
) {
    if (onFilterClick != null) {
        val filterDescription = stringResource(
            if (filterActive) R.string.browse_filter_active else R.string.browse_filter
        )
        IconButton(
            onClick = onFilterClick,
            modifier = Modifier
                .testTag("library_filter_button")
                .semantics { contentDescription = filterDescription }
        ) {
            Icon(
                imageVector = Icons.Default.FilterList,
                contentDescription = null,
                tint = if (filterActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
    if (onSortClick != null) {
        val sortDescription = stringResource(R.string.browse_sort)
        val sortStateDescription = if (sortActive) {
            stringResource(R.string.browse_filter_active)
        } else {
            null
        }
        IconButton(
            onClick = onSortClick,
            modifier = Modifier
                .testTag("library_sort_button")
                .semantics {
                    contentDescription = sortDescription
                    sortStateDescription?.let { stateDescription = it }
                }
        ) {
            Icon(
                imageVector = Icons.Default.Sort,
                contentDescription = null,
                tint = if (sortActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
    if (showSeriesCollapse) {
        val seriesCollapseLabel = stringResource(
            if (seriesCollapsed) {
                R.string.browse_expand_series
            } else {
                R.string.browse_collapse_series
            }
        )
        TextButton(
            onClick = onToggleSeriesCollapse,
            modifier = Modifier.semantics {
                contentDescription = seriesCollapseLabel
            }
        ) {
            Text(seriesCollapseLabel)
        }
    }
}

@Composable
private fun LibraryJumpRail(
    targets: List<Pair<Char, Int>>,
    direction: SortDirection,
    activeLabel: Char?,
    modifier: Modifier,
    enabledLabels: Set<Char>? = null,
    onJump: (Int) -> Unit,
    onUnavailableJump: ((Char) -> Unit)? = null
) {
    val targetsByLabel = targets.toMap()
    val railLabels = remember(direction) { catalogJumpRailLabels(direction) }
    val railState = rememberLazyListState()
    LaunchedEffect(activeLabel, direction) {
        val activeIndex = railLabels.indexOf(activeLabel)
        val visibleItems = railState.layoutInfo.visibleItemsInfo
        val firstVisibleIndex = visibleItems.firstOrNull()?.index
        val lastVisibleIndex = visibleItems.lastOrNull()?.index
        val activeItem = visibleItems.firstOrNull { it.index == activeIndex }
        val needsAutoScroll = if (activeItem != null) {
            jumpRailItemNeedsAutoScroll(
                itemOffset = activeItem.offset,
                itemSize = activeItem.size,
                viewportStartOffset = railState.layoutInfo.viewportStartOffset,
                viewportEndOffset = railState.layoutInfo.viewportEndOffset
            )
        } else {
            jumpRailNeedsAutoScroll(activeIndex, firstVisibleIndex, lastVisibleIndex)
        }
        if (needsAutoScroll) {
            railState.animateScrollToItem(activeIndex)
        }
    }
    LazyColumn(
        modifier = modifier
            .testTag("catalog_jump_rail")
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
            .heightIn(max = 560.dp),
        state = railState,
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(railLabels, key = { it }) { label ->
            val index = targetsByLabel[label]
            val canLoad = index == null && enabledLabels?.contains(label) == true && onUnavailableJump != null
            val isActive = label == activeLabel
            val jumpDescription = stringResource(R.string.browse_jump_to, label.toString())
            val currentPositionDescription = stringResource(
                R.string.browse_current_jump_position,
                label.toString()
            )
            val unavailableDescription = stringResource(
                R.string.browse_jump_unavailable,
                label.toString()
            )
            Box(
                modifier = Modifier
                    .size(if (isActive) 24.dp else 20.dp)
                    .clip(MaterialTheme.shapes.small)
                    .then(
                    if (isActive) {
                        Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                    } else {
                        Modifier
                    }
                ).then(
                    if (index != null) {
                        Modifier
                            .clickable { onJump(index) }
                            .semantics {
                                contentDescription = jumpDescription
                                if (isActive) stateDescription = currentPositionDescription
                            }
                    } else if (canLoad) {
                        Modifier
                            .clickable { onUnavailableJump?.invoke(label) }
                            .semantics {
                                contentDescription = jumpDescription
                                if (isActive) stateDescription = currentPositionDescription
                            }
                    } else {
                        Modifier.semantics {
                            contentDescription = unavailableDescription
                            disabled()
                        }
                    }
                ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label.toString(),
                    style = if (isActive) {
                        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.labelSmall
                    },
                    color = if (isActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else if (index != null || canLoad) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    }
                )
            }
        }
    }
}

internal data class DownloadTransferRow(
    val book: BookSummary,
    val fileId: String,
    val isActive: Boolean,
    val isFailed: Boolean,
    val progress: Float?,
    val isQueued: Boolean = false,
    val filename: String? = null
)

internal fun downloadTransferItemKey(row: DownloadTransferRow): String =
    "download-transfer-${row.fileId}"

internal fun downloadTransferRows(
    state: BrowserState,
    progressByFileId: Map<String, Float> = state.downloadProgressByFileId
): List<DownloadTransferRow> {
    val booksByFileId = (state.books + state.homeBooks)
        .filter { it.fileId != null }
        .associateBy { it.fileId!! }
    val fileIds = (
        state.downloadingFileIds +
            state.queuedDownloadFileIds +
            state.failedDownloadFileIds +
            state.downloadMetadataByFileId.keys +
            state.downloadBooksByFileId.keys
        ).toList().sorted()
    return fileIds.map { fileId ->
        val metadata = state.downloadMetadataByFileId[fileId]
        val book = state.downloadBooksByFileId[fileId] ?: metadata?.let { restored ->
            BookSummary(
                id = restored.bookId,
                libraryId = "",
                fileId = fileId,
                title = restored.title,
                mediaKind = restored.mediaKind,
                format = restored.mimeType
            )
        } ?: booksByFileId[fileId] ?: BookSummary(
            id = "download-$fileId",
            libraryId = "",
            fileId = fileId,
            title = "File $fileId"
        )
        DownloadTransferRow(
            book = book,
            fileId = fileId,
            filename = metadata?.filename ?: book.filename,
            isActive = fileId in state.downloadingFileIds,
            isQueued = fileId in state.queuedDownloadFileIds,
            isFailed = fileId in state.failedDownloadFileIds,
            progress = progressByFileId[fileId]
        )
    }
}

internal fun activeDownloadCount(rows: List<DownloadTransferRow>): Int = rows.count { it.isActive }

internal fun downloadProgressLabel(isQueued: Boolean, progress: Float?): String =
    if (isQueued) {
        progress?.let { "Waiting · ${(it * 100).toInt()}%" } ?: "Waiting…"
    } else {
        progress?.let { "Downloading · ${(it * 100).toInt()}%" } ?: "Downloading…"
    }

internal fun localBookDownloadFilename(book: BookSummary, state: BrowserState): String? {
    val candidateFileIds = state.downloadingFileIds.asSequence().sorted().filter { fileId ->
        fileId == book.fileId ||
            state.downloadBooksByFileId[fileId]?.id == book.id ||
            state.downloadMetadataByFileId[fileId]?.bookId == book.id
    }
    return candidateFileIds.mapNotNull { fileId ->
        state.downloadMetadataByFileId[fileId]?.filename
            ?: state.downloadBooksByFileId[fileId]?.filename
            ?: book.filename.takeIf { fileId == book.fileId }
    }.firstOrNull { it.isNotBlank() }
}

internal fun localBookHasActiveDownload(book: BookSummary, state: BrowserState): Boolean =
    state.downloadingFileIds.any { fileId ->
        fileId == book.fileId ||
            state.downloadBooksByFileId[fileId]?.id == book.id ||
            state.downloadMetadataByFileId[fileId]?.bookId == book.id
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadTransfersSection(
    rows: List<DownloadTransferRow>,
    onDownload: (BookSummary) -> Unit,
    onCancelDownload: (BookSummary) -> Unit,
    onClearFailedDownload: (BookSummary) -> Unit,
    onClearAllFailedDownloads: () -> Unit
) {
    val failedRows = rows.filter { it.isFailed && !it.isActive }
    val activeCount = activeDownloadCount(rows)
    val waitingCount = rows.count { it.isQueued }
    var isExpanded by rememberSaveable { mutableStateOf(true) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("local-downloads-section")
    ) {
        val sectionMaxHeight = maxHeight
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.browse_transfers), style = MaterialTheme.typography.titleLarge)
                    if (activeCount > 0 || waitingCount > 0) {
                        val transferCountLabel = listOfNotNull(
                            if (activeCount > 0) {
                                stringResource(R.string.browse_downloading_count, activeCount)
                            } else {
                                null
                            },
                            if (waitingCount > 0) {
                                stringResource(R.string.browse_waiting_count, waitingCount)
                            } else {
                                null
                            }
                        ).joinToString(" · ")
                        Text(
                            text = transferCountLabel,
                            modifier = Modifier.testTag("local-downloads-active-count"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (failedRows.isNotEmpty()) {
                        TextButton(onClick = onClearAllFailedDownloads) { Text(stringResource(R.string.browse_clear_all)) }
                    }
                    IconButton(
                        onClick = { isExpanded = !isExpanded },
                        modifier = Modifier.testTag("local-downloads-toggle")
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (isExpanded) {
                                stringResource(R.string.browse_collapse_downloads)
                            } else {
                                stringResource(R.string.browse_expand_downloads)
                            }
                        )
                    }
                }
            }
            if (isExpanded) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = sectionMaxHeight / 2)
                        .testTag("local-downloads-list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = rows.filter { it.isActive || it.isQueued } + failedRows,
                        key = ::downloadTransferItemKey
                    ) { row ->
                        DownloadTransferRowItem(
                            row = row,
                            onAction = {
                                if (row.isActive || row.isQueued) onCancelDownload(row.book) else onDownload(row.book)
                            },
                            actionLabel = stringResource(
                                if (row.isActive || row.isQueued) {
                                    R.string.common_cancel
                                } else {
                                    R.string.common_retry
                                }
                            ),
                            onClear = if (row.isActive || row.isQueued) null else ({ onClearFailedDownload(row.book) })
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@StringRes
internal fun downloadProgressLabelRes(isQueued: Boolean, hasProgress: Boolean): Int = when {
    isQueued && hasProgress -> R.string.browse_waiting_progress
    isQueued -> R.string.browse_waiting
    hasProgress -> R.string.browse_downloading_progress
    else -> R.string.browse_downloading_ellipsis
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadTransferRowItem(
    row: DownloadTransferRow,
    onAction: () -> Unit,
    actionLabel: String,
    onClear: (() -> Unit)? = null
) {
    Card(modifier = Modifier.fillMaxWidth().testTag("download-row-${row.fileId}")) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                row.book.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("download-row-${row.fileId}-title")
                    .basicMarquee(iterations = Int.MAX_VALUE),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            row.filename?.takeIf { it.isNotBlank() }?.let { filename ->
                Text(
                    text = filename,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("download-row-${row.fileId}-filename"),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (row.isActive || row.isQueued) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        row.progress?.let { progress ->
                            Text(
                                stringResource(
                                    downloadProgressLabelRes(row.isQueued, true),
                                    (progress * 100).toInt()
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().testTag("download-row-${row.fileId}-progress")
                            )
                        } ?: run {
                            Text(
                                stringResource(downloadProgressLabelRes(row.isQueued, false)),
                                style = MaterialTheme.typography.bodySmall
                            )
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().testTag("download-row-${row.fileId}-progress")
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onAction,
                        modifier = Modifier.testTag("download-row-${row.fileId}-action")
                    ) { Text(actionLabel) }
                }
            } else {
                Text(stringResource(R.string.browse_download_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onAction,
                        modifier = Modifier.testTag("download-row-${row.fileId}-action")
                    ) { Text(actionLabel) }
                    onClear?.let { clear ->
                        TextButton(onClick = clear) { Text(stringResource(R.string.browse_clear)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalBooksScreen(
    state: BrowserState,
    modifier: Modifier,
    loader: suspend () -> List<BookSummary>?,
    onBrowse: () -> Unit,
    libraryId: String?,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onDownload: (BookSummary) -> Unit,
    onCancelDownload: (BookSummary) -> Unit,
    onClearFailedDownload: (BookSummary) -> Unit,
    onClearAllFailedDownloads: () -> Unit,
    confirmDeleteLocalCopy: Boolean,
    onDeleteLocalCopies: (List<BookSummary>) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    appPreferences: AppPreferences,
    onAppPreferencesChange: (AppPreferences) -> Unit
) {
    var isRefreshing by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    // Starts from the account's last list, like the library's local-books shelf, so a return
    // visit doesn't show the loading state first. Unlike the shelf it reads local copies again
    // on every visit, since downloads finished or removed by the background worker don't move
    // the revision, and a refresh reads them again too.
    val shelf = rememberLocalBooksShelf(
        state,
        loader,
        reloadOnEntry = true,
        reloadKey = reloadKey,
        // Reads reloadKey's live value: a refresh started since this load does the clearing.
        onLoadFinished = { finishedReloadKey -> if (finishedReloadKey == reloadKey) isRefreshing = false }
    )
    val books = shelf.books
    val onRefresh: () -> Unit = {
        if (!isRefreshing) {
            isRefreshing = true
            reloadKey += 1
        }
    }
    val persistenceKey = "local:${libraryId ?: "all"}"
    val lockedFilter = appPreferences.lockedBookFilters[persistenceKey]?.let(::bookBrowseFilterFromStorage)
    var filter by remember(libraryId, lockedFilter) { mutableStateOf(lockedFilter ?: BookBrowseFilter()) }
    var showFilter by rememberSaveable { mutableStateOf(false) }
    var showSort by rememberSaveable { mutableStateOf(false) }
    val scopedBooks = remember(books, libraryId) {
        books.orEmpty().filter { libraryId == null || it.libraryId == libraryId }
    }
    val filteredBooks = remember(scopedBooks, filter) {
        filterAndSortLocalBooks(scopedBooks, filter)
    }
    val downloadProgress = currentDownloadProgress(state)
    val transferRows = remember(
        state.downloadingFileIds,
        state.failedDownloadFileIds,
        downloadProgress,
        state.downloadBooksByFileId,
        state.downloadMetadataByFileId,
        state.books,
        state.homeBooks
    ) {
        downloadTransferRows(state, downloadProgress)
    }
    PullToRefreshLayout(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("local_books_pull_to_refresh")
    ) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (transferRows.isNotEmpty()) {
            DownloadTransfersSection(
                rows = transferRows,
                onDownload = onDownload,
                onCancelDownload = onCancelDownload,
                onClearFailedDownload = onClearFailedDownload,
                onClearAllFailedDownloads = onClearAllFailedDownloads
            )
        }
        Text(
            stringResource(
                R.string.browse_available_offline_with_size,
                formatByteSize(books.orEmpty().mapNotNull { it.offlineSizeBytes }.sum())
            ),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("downloads-offline-section")
        )
        Box(modifier = Modifier.weight(1f)) {
            val localLibraryName = state.libraries.firstOrNull { it.id == libraryId }?.name
            val localBooksTitle = if (localLibraryName != null) {
                stringResource(R.string.browse_local_books_title, localLibraryName)
            } else {
                stringResource(R.string.browse_local_books)
            }
            if (books != null && scopedBooks.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.browse_no_local_books), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.browse_local_books_empty_help),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onBrowse) { Text(stringResource(R.string.browse_browse)) }
                }
            } else LibraryBooks(
                state = state.copy(
                    books = filteredBooks,
                    isLoadingBooks = shelf.isLoading,
                    isOfflineSnapshot = false
                ),
                modifier = Modifier,
                coverLoader = coverLoader,
                onBookSelected = onBookSelected,
                onDownload = onDownload,
                onCancelDownload = onCancelDownload,
                onClearFailedDownload = onClearFailedDownload,
                titleOverride = localBooksTitle,
                emptyMessage = stringResource(R.string.browse_no_books_match_filters),
                allowSeriesCollapse = false,
                totalBooks = filteredBooks.size,
                filter = filter,
                onMarkAsRead = onMarkAsRead,
                onMarkAsUnread = onMarkAsUnread,
                onMarkAsStatus = onMarkAsStatus,
                onDeleteLocalCopy = onDeleteLocalCopy,
                confirmDeleteLocalCopy = confirmDeleteLocalCopy,
                onDeleteLocalCopies = onDeleteLocalCopies,
                onFilterClick = {
                    showSort = false
                    showFilter = true
                },
                onSortClick = {
                    showFilter = false
                    showSort = true
                }
            )
        }
    }
    }
    if (showFilter) {
        BookFilterSheet(
            initial = filter,
            initialLocked = appPreferences.lockedBookFilters.containsKey(persistenceKey),
            onDismiss = { showFilter = false },
            onApply = { nextFilter, locked ->
                val nextFilters = appPreferences.lockedBookFilters.toMutableMap().apply {
                    if (locked) put(persistenceKey, nextFilter.toStorageValue()) else remove(persistenceKey)
                }
                onAppPreferencesChange(appPreferences.copy(lockedBookFilters = nextFilters))
                filter = nextFilter
                showFilter = false
            }
        )
    }
    if (showSort) {
        BookFilterSheet(
            initial = filter,
            initialLocked = appPreferences.lockedBookFilters.containsKey(persistenceKey),
            mode = BookFilterSheetMode.SORT,
            onDismiss = { showSort = false },
            onApply = { nextFilter, locked ->
                val nextFilters = appPreferences.lockedBookFilters.toMutableMap().apply {
                    if (locked) put(persistenceKey, nextFilter.toStorageValue()) else remove(persistenceKey)
                }
                onAppPreferencesChange(appPreferences.copy(lockedBookFilters = nextFilters))
                filter = nextFilter
                showSort = false
            }
        )
    }
}

@Composable
private fun LibraryBookList(
    title: String,
    books: List<BookSummary>,
    state: BrowserState,
    modifier: Modifier,
    isLoading: Boolean,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onDownload: (BookSummary) -> Unit,
    onCancelDownload: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    onClearFailedDownload: (BookSummary) -> Unit = {}
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            Text(
                if (isLoading) title else pluralStringResource(R.plurals.browse_result_count, books.size, books.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.testTag("catalog-search-result-count")
            )
        }
        if (isLoading) item { LoadingFeedRow(stringResource(R.string.browse_loading_books)) }
        if (!isLoading && books.isEmpty()) {
            item { Text(stringResource(R.string.browse_search_no_matches), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(books, key = { localBookItemKey(it, null) }) { book ->
            LibraryBookCard(
                book = book,
                downloadState = state.libraryCardDownloadState(book),
                coverLoader = coverLoader,
                onBookSelected = onBookSelected,
                onDownload = onDownload,
                onCancelDownload = onCancelDownload,
                onClearFailedDownload = onClearFailedDownload,
                onDeleteLocalCopy = onDeleteLocalCopy,
                onMarkAsRead = onMarkAsRead,
                onMarkAsUnread = onMarkAsUnread,
                onMarkAsStatus = onMarkAsStatus
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryBookCard(
    book: BookSummary,
    downloadState: CardDownloadState,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onDownload: (BookSummary) -> Unit,
    onCancelDownload: (BookSummary) -> Unit,
    onClearFailedDownload: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)? = null
) {
    val fileId = book.fileId
    val isDownloading = downloadState.isDownloading
    val downloadFilename = downloadState.downloadFilename
    val failed = downloadState.failed
    val offline = downloadState.offline
    val canMark = !offline
    val hasActions = canMark || book.isDownloaded || isDownloading
    var showActions by remember(book.id) { mutableStateOf(false) }
    var showStatusMenu by remember(book.id) { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_result_book_${book.id}")
            .combinedClickable(
                onClick = { onBookSelected(book) },
                onLongClick = if (hasActions) ({ showActions = true }) else null
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(modifier = Modifier.width(48.dp)) {
                BookCover(book, coverLoader, useIntrinsicThumbnailAspectRatio = true)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                downloadFilename?.takeIf { it.isNotBlank() }?.let { filename ->
                    Text(
                        text = filename,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("local-book-${fileId}-downloading-filename"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                book.author?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                BookAvailableFormatsLabel(book)
                Text(nativeBookStatus(book, offline), style = MaterialTheme.typography.bodySmall)
            }
            if (hasActions) {
                Box {
                    IconButton(onClick = { showActions = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.browse_more_options_for, book.title)
                        )
                    }
                    DropdownMenu(
                        expanded = showActions,
                        onDismissRequest = { showActions = false }
                    ) {
                        onMarkAsStatus?.takeIf { canMark }?.let { markAsStatus ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_mark_as)) },
                                onClick = {
                                    showActions = false
                                    showStatusMenu = true
                                }
                            )
                        }
                        if (canMark && onMarkAsStatus == null) DropdownMenuItem(
                            text = { Text(stringResource(R.string.browse_mark_as_read)) },
                            onClick = {
                                showActions = false
                                onMarkAsRead(book)
                            }
                        )
                        if (canMark && onMarkAsStatus == null) DropdownMenuItem(
                            text = { Text(stringResource(R.string.browse_mark_as_unread)) },
                            onClick = {
                                showActions = false
                                onMarkAsUnread(book)
                            }
                        )
                        when {
                            isDownloading -> DropdownMenuItem(text = { Text(stringResource(R.string.common_cancel)) }, onClick = { showActions = false; onCancelDownload(book) })
                            failed && canMark -> {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (book.isDownloaded) {
                                                stringResource(R.string.browse_update_local)
                                            } else {
                                                stringResource(R.string.common_retry)
                                            }
                                        )
                                    },
                                    onClick = { showActions = false; onDownload(book) }
                                )
                                DropdownMenuItem(text = { Text(stringResource(R.string.browse_clear)) }, onClick = { showActions = false; onClearFailedDownload(book) })
                            }
                            book.isDownloaded -> DropdownMenuItem(text = { Text(stringResource(R.string.browse_delete_local)) }, onClick = { showActions = false; onDeleteLocalCopy(book) })
                            fileId != null && !book.isServerMissing && !offline -> DropdownMenuItem(text = { Text(stringResource(R.string.browse_download_local)) }, onClick = { showActions = false; onDownload(book) })
                        }
                    }
                    onMarkAsStatus?.takeIf { canMark }?.let { markAsStatus ->
                        BookDetailReadingStatusMenu(
                            expanded = showStatusMenu,
                            currentStatus = book.readStatus,
                            onDismissRequest = { showStatusMenu = false },
                            onStatusSelected = { status ->
                                showStatusMenu = false
                                markAsStatus(book, status)
                            }
                        )
                    }
                }
            }
        }
    }
}

private enum class BookDetailFileLoadState {
    LOADING,
    RESOLVED,
    FAILED
}

private fun BookDetailInfo.withCurrentBook(currentBook: BookSummary): BookDetailInfo =
    copy(
        book = book.copy(
            localPath = currentBook.localPath,
            progressLabel = currentBook.progressLabel ?: book.progressLabel,
            progressPercent = currentBook.progressPercent ?: book.progressPercent,
            progressPositionMs = currentBook.progressPositionMs ?: book.progressPositionMs,
            progressPageIndex = currentBook.progressPageIndex ?: book.progressPageIndex,
            lastReadAtMillis = currentBook.lastReadAtMillis ?: book.lastReadAtMillis,
            readStatus = currentBook.readStatus ?: book.readStatus,
            isRead = currentBook.isRead,
            updatedAtMillis = currentBook.updatedAtMillis ?: book.updatedAtMillis,
            downloadedSourceUpdatedAtMillis = currentBook.downloadedSourceUpdatedAtMillis
        )
    )

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun BookDetails(
    book: BookSummary,
    openSessionHistory: Boolean,
    state: BrowserState,
    modifier: Modifier,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    detailLoader: suspend (BookSummary) -> BookDetailInfo?,
    cachedDetailLoader: suspend (BookSummary) -> BookDetailInfo? = { null },
    epubImageLibrarySourceLoader: suspend (BookSummary, Boolean) -> EpubImageLibrarySourceResult,
    onDownloadForEpubImageLibrary: (BookSummary, (BookSummary) -> Unit) -> Unit,
    appPreferences: AppPreferences,
    sessionHistoryLoader: suspend (BookSummary) -> List<AudiobookSessionEvent>,
    localReadingSessionHistoryLoader: suspend (BookSummary) -> List<LocalReadingSessionEvent> = { emptyList() },
    onSessionHistoryEntryClick: (BookSummary, Long) -> Unit,
    onClearSessionHistory: (BookSummary) -> Unit,
    serverReadingSessionsLoader: suspend (String) -> BookReadingSessionsResult,
    serverReadingAttemptsLoader: suspend (String) -> ReadingAttemptsResult,
    onBookUserRatingChange: suspend (BookSummary, Double?) -> BookDetailInfo?,
    onBookCawpileChange: suspend (BookSummary, CawpileRating) -> BookDetailInfo? = { _, _ -> null },
    onClearBookCawpile: suspend (BookSummary) -> BookDetailInfo? = { null },
    userRatingAvailable: Boolean = true,
    seriesDetailLoader: suspend (String) -> SeriesDetailInfo?,
    seriesDetailAvailable: Boolean = true,
    onRead: (BookSummary) -> Unit,
    onPreview: (BookSummary) -> Unit,
    onDownload: (BookSummary) -> Unit,
    onDownloadSingleFile: (BookSummary) -> Unit = onDownload,
    onCancelDownload: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onDeleteSingleLocalCopy: (BookSummary) -> Unit = onDeleteLocalCopy,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)?,
    readingStatusOptions: List<BookReadStatus> = BOOK_READ_STATUS_OPTIONS,
    onSeriesSelected: (String) -> Unit,
    onAuthorSelected: (String) -> Unit,
    onBookSelected: (BookSummary) -> Unit,
    onSeriesNeighborSelected: (BookSummary, Boolean) -> Unit = { book, _ -> onBookSelected(book) },
    onGenreSelected: (String) -> Unit
) {
    val context = LocalContext.current
    val canonicalStateBook = state.books.firstOrNull {
        it.id == book.id && (book.fileId == null || it.fileId == book.fileId)
    } ?: state.homeBooks.firstOrNull {
        it.id == book.id && (book.fileId == null || it.fileId == book.fileId)
    }
    val stateBook = canonicalStateBook ?: book
    val currentBook = stateBook.fileId?.let { fileId ->
        if (state.localFilePathOverrides.containsKey(fileId)) {
            stateBook.copy(localPath = state.localFilePathOverrides[fileId])
        } else {
            stateBook
        }
    } ?: stateBook
    val currentFileId = currentBook.fileId
    val currentBookIsDownloading = currentFileId != null && currentFileId in state.downloadingFileIds
    var isRefreshing by remember(currentBook.id, currentBook.fileId) { mutableStateOf(false) }
    var reloadKey by remember(currentBook.id, currentBook.fileId) { mutableIntStateOf(0) }
    var isInitialDetailLoadComplete by remember(currentBook.id, currentBook.fileId) { mutableStateOf(false) }
    var fileLoadState by remember(currentBook.id, currentBook.fileId) {
        mutableStateOf(BookDetailFileLoadState.LOADING)
    }
    val detail by key(currentBook.id, currentBook.fileId) {
        produceState(
            initialValue = BookDetailInfo(currentBook),
            currentBook.id,
            currentBook.fileId,
            currentBook.updatedAtMillis,
            currentBook.localPath,
            currentBookIsDownloading,
            reloadKey
        ) {
            if (fileLoadState != BookDetailFileLoadState.RESOLVED) {
                fileLoadState = BookDetailFileLoadState.LOADING
            }
            val cachedDetail = runCatching { cachedDetailLoader(currentBook) }.getOrNull()
            if (cachedDetail != null) {
                value = cachedDetail.withCurrentBook(currentBook)
                if (cachedDetail.availableFiles.isNotEmpty()) {
                    fileLoadState = BookDetailFileLoadState.RESOLVED
                    isInitialDetailLoadComplete = true
                }
            }
            try {
                val authoritativeDetail = detailLoader(currentBook)
                if (authoritativeDetail != null) {
                    value = authoritativeDetail.withCurrentBook(currentBook)
                    fileLoadState = BookDetailFileLoadState.RESOLVED
                } else if (fileLoadState != BookDetailFileLoadState.RESOLVED) {
                    fileLoadState = BookDetailFileLoadState.FAILED
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                if (fileLoadState != BookDetailFileLoadState.RESOLVED) {
                    fileLoadState = BookDetailFileLoadState.FAILED
                }
            } finally {
                isRefreshing = false
                isInitialDetailLoadComplete = true
            }
        }
    }
    val onRefresh: () -> Unit = {
        if (!isRefreshing && !currentBookIsDownloading) {
            isRefreshing = true
            reloadKey += 1
        }
    }
    var showCoverViewer by rememberSaveable(book.id) { mutableStateOf(false) }
    var displayedUserRating by remember(book.id) { mutableStateOf(detail.userRating) }
    var showRatingDialog by rememberSaveable(book.id) { mutableStateOf(false) }
    var ratingDraft by remember(book.id) { mutableStateOf<Double?>(null) }
    var showCawpileSheet by rememberSaveable(book.id) { mutableStateOf(false) }
    var returnToRatingDialogAfterCawpile by rememberSaveable(book.id) { mutableStateOf(false) }
    val dismissCawpileSheet = {
        showCawpileSheet = false
        if (returnToRatingDialogAfterCawpile && userRatingAvailable) {
            showRatingDialog = true
        }
        returnToRatingDialogAfterCawpile = false
    }
    var displayedCawpile by remember(book.id) { mutableStateOf(detail.cawpile) }
    var isUserRatingUpdating by remember(book.id) { mutableStateOf(false) }
    val userRatingScope = rememberCoroutineScope()
    LaunchedEffect(book.id, detail.userRating) {
        if (!isUserRatingUpdating) {
            displayedUserRating = detail.userRating
        }
    }
    LaunchedEffect(book.id, detail.cawpile) {
        if (!isUserRatingUpdating) displayedCawpile = detail.cawpile
    }
    var selectedFileId by remember(book.id, currentBook.fileId) { mutableStateOf(currentBook.fileId) }
    var hasAppliedInitialFileSelection by remember(book.id, currentBook.fileId) { mutableStateOf(false) }
    var showAvailableFileSheet by rememberSaveable(book.id, currentBook.fileId) { mutableStateOf(false) }
    var fileDetailsGroupKey by rememberSaveable(book.id, currentBook.fileId) { mutableStateOf<String?>(null) }
    var showLocalDeleteFilePicker by rememberSaveable(book.id, currentBook.fileId) { mutableStateOf(false) }
    var pendingLocalDeleteFiles by remember { mutableStateOf<List<BookSummary>?>(null) }
    LaunchedEffect(book.id, currentBook.fileId, isInitialDetailLoadComplete, detail.availableFiles) {
        if (!hasAppliedInitialFileSelection && isInitialDetailLoadComplete) {
            hasAppliedInitialFileSelection = true
            selectedFileId = resolveInitialSelectedFileId(
                availableFiles = detail.availableFiles,
                localFilePathOverrides = state.localFilePathOverrides,
                currentFileId = currentBook.fileId
            )
        }
    }
    val availableFilesForPresentation = detail.availableFiles.map { option ->
        option.fileId?.takeIf { it in state.localFilePathOverrides }?.let { fileId ->
            option.copy(book = option.book.copy(localPath = state.localFilePathOverrides[fileId]))
        } ?: option
    }
    val localDeleteOptions = localDeleteFileOptions(availableFilesForPresentation)
    fun requestLocalFileDeletion() {
        if (localDeleteOptions.isNotEmpty()) {
            showLocalDeleteFilePicker = true
        }
    }
    val selectedFile = availableFilesForPresentation.firstOrNull { it.fileId == selectedFileId }
    val selectedGroup = availableFileGroups(availableFilesForPresentation).firstOrNull { group ->
        selectedFile?.fileId in group.options.map { it.fileId }
    }
    val selectedGroupIsMultipart = selectedGroup?.let(::availableFileGroupIsMultipart) == true
    val selectedGroupProgress = selectedGroup?.let(::availableFileGroupDownloadProgress)
    val selectedBaseBook = selectedFile?.book ?: detail.book
    val selectedStateBook = if (selectedBaseBook.fileId == currentBook.fileId) currentBook else selectedBaseBook
    val selectedLocalPath = selectedBaseBook.fileId?.let { state.localFilePathOverrides[it] }
        ?: selectedStateBook.localPath
    val displayBook = selectedBaseBook.copy(
        localPath = selectedLocalPath,
        progressLabel = selectedStateBook.progressLabel ?: selectedBaseBook.progressLabel,
        progressPercent = selectedStateBook.progressPercent ?: selectedBaseBook.progressPercent,
        progressPositionMs = selectedStateBook.progressPositionMs ?: selectedBaseBook.progressPositionMs,
        progressPageIndex = selectedStateBook.progressPageIndex ?: selectedBaseBook.progressPageIndex,
        lastReadAtMillis = selectedStateBook.lastReadAtMillis ?: selectedBaseBook.lastReadAtMillis,
        readStatus = selectedStateBook.readStatus ?: selectedBaseBook.readStatus,
        isRead = selectedStateBook.isRead,
        updatedAtMillis = selectedStateBook.updatedAtMillis ?: selectedBaseBook.updatedAtMillis,
        downloadedSourceUpdatedAtMillis = selectedStateBook.downloadedSourceUpdatedAtMillis,
        audioChapters = selectedBaseBook.audioChapters.ifEmpty { detail.audioChapters }
    )
    var showEpubImageLibrary by rememberSaveable(displayBook.id, displayBook.fileId) {
        mutableStateOf(false)
    }
    var showEpubRemoteConsent by rememberSaveable(displayBook.id, displayBook.fileId) {
        mutableStateOf(false)
    }
    var epubImageCatalog by remember(displayBook.id, displayBook.fileId) {
        mutableStateOf<EpubImageCatalog?>(null)
    }
    var epubImageLibraryMessage by remember(displayBook.id, displayBook.fileId) {
        mutableStateOf<String?>(null)
    }
    var isLoadingEpubImageLibrary by remember(displayBook.id, displayBook.fileId) {
        mutableStateOf(false)
    }
    val epubImageLibraryScope = rememberCoroutineScope()
    fun openEpubImageLibrary(
        bookToOpen: BookSummary = displayBook,
        allowRemoteCache: Boolean
    ) {
        if (isLoadingEpubImageLibrary) return
        epubImageLibraryScope.launch {
            isLoadingEpubImageLibrary = true
            epubImageLibraryMessage = null
            epubImageCatalog = null
            val source = try {
                epubImageLibrarySourceLoader(bookToOpen, allowRemoteCache)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                EpubImageLibrarySourceResult.Error(
                    context.getString(R.string.browse_epub_prepare_failed)
                )
            }
            when (source) {
                is EpubImageLibrarySourceResult.Ready -> {
                    val catalog = try {
                        withContext(Dispatchers.IO) {
                            EpubImageLibraryScanner.scan(
                                source.file,
                                appPreferences.epubImageMinimumDimensionPx
                            )
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Throwable) {
                        null
                    }
                    if (catalog == null) {
                        epubImageLibraryMessage =
                            context.getString(R.string.browse_epub_inspect_failed)
                    } else if (catalog.entries.isEmpty()) {
                        epubImageLibraryMessage = context.getString(
                            R.string.browse_no_raster_images,
                            appPreferences.epubImageMinimumDimensionPx,
                            appPreferences.epubImageMinimumDimensionPx
                        )
                    } else {
                        epubImageCatalog = catalog
                        showEpubImageLibrary = true
                    }
                }
                EpubImageLibrarySourceResult.RemoteConsentRequired -> {
                    if (state.isOfflineSnapshot) {
                        epubImageLibraryMessage =
                            context.getString(R.string.browse_epub_not_downloaded_offline)
                    } else {
                        showEpubRemoteConsent = true
                    }
                }
                is EpubImageLibrarySourceResult.Unavailable -> {
                    epubImageLibraryMessage = source.message.ifBlank {
                        context.getString(R.string.browse_epub_not_local)
                    }
                }
                is EpubImageLibrarySourceResult.Error -> {
                    epubImageLibraryMessage = source.message
                }
            }
            isLoadingEpubImageLibrary = false
        }
    }
    val selectedGroupFileIds = selectedGroup?.options.orEmpty().mapNotNull { it.fileId }.toSet()
    val isDownloading = selectedGroupFileIds.any {
        it in state.downloadingFileIds || it in state.queuedDownloadFileIds
    }
    val groupDownloadFailed = selectedGroupFileIds.any { it in state.failedDownloadFileIds }
    val groupPermissionDenied = selectedGroupFileIds.any { it in state.permissionDeniedDownloadFileIds }
    fun cancelSelectedGroupDownloads() {
        val fileIdsToCancel = selectedGroup?.let {
            availableFileGroupFileIdsToCancel(
                group = it,
                downloadingFileIds = state.downloadingFileIds,
                queuedFileIds = state.queuedDownloadFileIds
            )
        }.orEmpty()
        if (fileIdsToCancel.isEmpty()) {
            onCancelDownload(displayBook)
        } else {
            fileIdsToCancel.forEach { fileId ->
                selectedGroup?.options?.firstOrNull { it.fileId == fileId }?.book?.let(onCancelDownload)
            }
        }
    }
    val showSessionHistoryButton = showBookDetailSessionHistoryButton(displayBook)
    var showSessionHistory by remember(displayBook.id, displayBook.fileId, openSessionHistory) {
        mutableStateOf(openSessionHistory)
    }
    var sessionHistory by remember(displayBook.id, displayBook.fileId) {
        mutableStateOf<List<AudiobookSessionEvent>>(emptyList())
    }
    var localReadingSessions by remember(displayBook.id, displayBook.fileId) {
        mutableStateOf<List<LocalReadingSessionEvent>>(emptyList())
    }
    LaunchedEffect(state.serverUrl, displayBook.id, displayBook.fileId, displayBook.mediaKind) {
        if (displayBook.mediaKind != MediaKind.AUDIO) {
            localReadingSessions = localReadingSessionHistoryLoader(displayBook)
        } else {
            localReadingSessions = emptyList()
        }
    }
    LaunchedEffect(showSessionHistory, state.serverUrl, displayBook.id, displayBook.fileId, displayBook.mediaKind) {
        if (showSessionHistory && displayBook.mediaKind != MediaKind.AUDIO) {
            localReadingSessions = localReadingSessionHistoryLoader(displayBook)
        }
    }
    var showClearSessionHistory by remember(displayBook.id, displayBook.fileId) {
        mutableStateOf(false)
    }
    LaunchedEffect(state.serverUrl, displayBook.id, displayBook.fileId, displayBook.mediaKind) {
        sessionHistory = if (displayBook.mediaKind == MediaKind.AUDIO) {
            sessionHistoryLoader(displayBook.copy(fileId = null))
        } else {
            emptyList()
        }
    }
    var serverReadingSessions by remember(displayBook.id) {
        mutableStateOf<BookReadingSessionsResult?>(null)
    }
    var serverReadingAttempts by remember(displayBook.id) {
        mutableStateOf<ReadingAttemptsResult?>(null)
    }
    var isLoadingServerReadingHistory by remember(displayBook.id) { mutableStateOf(false) }
    LaunchedEffect(state.serverUrl, displayBook.id, displayBook.mediaKind, displayBook.readStatus, state.isOfflineSnapshot) {
        if (showSessionHistoryButton && !state.isOfflineSnapshot) {
            isLoadingServerReadingHistory = true
            try {
                serverReadingSessions = serverReadingSessionsLoader(displayBook.id)
                serverReadingAttempts = serverReadingAttemptsLoader(displayBook.id)
            } finally {
                isLoadingServerReadingHistory = false
            }
        } else {
            serverReadingSessions = null
            serverReadingAttempts = null
        }
    }
    val fileId = displayBook.fileId
    val downloadProgress = fileId?.let { currentDownloadProgress(state)[it] }
    val downloadFailed = fileId != null && fileId in state.failedDownloadFileIds
    val permissionDenied = fileId != null && fileId in state.permissionDeniedDownloadFileIds
    val unavailableOffline = state.isOfflineSnapshot && !displayBook.isDownloaded
    val seriesKey = displayBook.seriesId ?: displayBook.seriesName
    val seriesDetailKey = seriesDetailCacheKey(seriesKey, displayBook.libraryId)
    val localSeriesBooks = remember(state.books, state.homeBooks, displayBook, seriesKey) {
        (state.books + state.homeBooks + displayBook)
            .distinctBy { it.id }
            .filter { candidate -> booksShareSeries(displayBook, candidate) }
    }
    var loadedSeriesBooks by remember(seriesDetailKey) { mutableStateOf<List<BookSummary>?>(null) }
    LaunchedEffect(seriesDetailKey, state.isOfflineSnapshot, seriesDetailAvailable) {
        if (seriesDetailAvailable && seriesKey != null && !state.isOfflineSnapshot && loadedSeriesBooks == null) {
            loadedSeriesBooks = seriesDetailLoader(seriesKey)?.books?.takeIf { it.isNotEmpty() }
        }
    }
    val seriesBooks = remember(localSeriesBooks, loadedSeriesBooks) {
        (loadedSeriesBooks.orEmpty() + localSeriesBooks).distinctBy { it.id }
    }
    val seriesNeighbors = remember(displayBook, seriesBooks, state.libraries, seriesDetailAvailable) {
        if (seriesDetailAvailable) {
            seriesBookNeighbors(displayBook, seriesBooks, state.libraries.map { it.id })
        } else {
            SeriesBookNeighbors(previous = null, next = null, total = 0)
        }
    }
    val otherVersions = remember(displayBook, seriesBooks) {
        bookDetailOtherVersions(displayBook, seriesBooks)
    }
    val libraryNamesById = remember(state.libraries) {
        state.libraries.associate { it.id to it.name }
    }
    val publisherLabel = stringResource(R.string.browse_publisher)
    val publishedLabel = stringResource(R.string.browse_published)
    val languageLabel = stringResource(R.string.browse_language)
    val pagesLabel = stringResource(R.string.browse_pages)
    val libraryLabel = stringResource(R.string.browse_library)
    val formatLabel = stringResource(R.string.browse_format)
    val durationLabel = stringResource(R.string.browse_duration)
    val fileSizeLabel = stringResource(R.string.browse_file_size)
    val filesLabel = stringResource(R.string.browse_files)
    val offlineLabel = stringResource(R.string.browse_offline)
    val availableLabel = stringResource(R.string.browse_available)
    val publicationMetadata = buildList {
        detail.publisher?.let { add(publisherLabel to it) }
        detail.publishedDate?.let { add(publishedLabel to it) }
        detail.language?.let { add(languageLabel to it) }
        detail.pageCount?.let { add(pagesLabel to it.toString()) }
    }
    val identifierMetadata = buildList {
        detail.isbn13?.let { add("ISBN-13" to it) }
        detail.isbn10?.let { add("ISBN-10" to it) }
    }
    val fileMetadata = buildList {
        detail.libraryName?.let { add(libraryLabel to it) }
        displayBook.format?.let { add(formatLabel to it.uppercase()) }
        detail.durationSeconds?.takeIf { it > 0 }?.let {
            add(durationLabel to formatDetailDuration(it))
        }
        detail.totalSizeBytes?.takeIf { it > 0 }?.let {
            add(fileSizeLabel to formatFileSize(it))
        }
        if (detail.fileCount > 1) add(filesLabel to detail.fileCount.toString())
        if (displayBook.isDownloaded) add(offlineLabel to availableLabel)
    }
    val progressSourceBook = bookDetailProgressSourceBook(currentBook, detail.availableFiles)
    val progressSourceFormat = currentBook.progressSourceFormat?.takeIf { it.isNotBlank() }
        ?: progressSourceBook?.let { source ->
            bookDetailProgressFormatLabel(source).takeIf { it.isNotBlank() }
        }
    val progressSourcePercent = bookDetailProgressPercentText(currentBook)
        ?: progressSourceBook?.let(::bookDetailProgressPercentText)
        ?: currentBook.progressPercent?.takeIf { it.isFinite() }
            ?.let(::formatBookDetailProgressPercent)
    val readingProgressStatusRes = bookDetailReadingProgressStatusRes(displayBook)
    val readingProgressLabel = if (progressSourcePercent != null && progressSourceFormat != null) {
        stringResource(R.string.browse_format_progress, progressSourceFormat, progressSourcePercent)
    } else if (progressSourcePercent != null) {
        stringResource(R.string.browse_book_progress, progressSourcePercent)
    } else {
        readingProgressStatusRes?.let { stringResource(it) }
    }

    if (showCoverViewer) {
        FullScreenCoverViewer(
            book = displayBook,
            coverOptions = bookCoverViewerOptions(
                displayBook,
                availableFilesForPresentation.map { it.book }
            ),
            coverLoader = coverLoader,
            onDismiss = { showCoverViewer = false }
        )
    }

    PullToRefreshLayout(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("book_detail_pull_to_refresh")
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            val openCoverDescription = stringResource(
                R.string.browse_open_fullscreen_cover,
                displayBook.title
            )
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier.width(92.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCoverViewer = true }
                            .semantics {
                                contentDescription = openCoverDescription
                            }
                    ) {
                        BookCover(
                            displayBook,
                            coverLoader,
                            progressPercentOverride = bookDetailCoverProgressPercent(
                                currentBook,
                                displayBook,
                                progressSourceBook
                            ),
                            useIntrinsicThumbnailAspectRatio = true
                        )
                    }
                    readingProgressLabel?.let { label ->
                        Text(
                            text = label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("book-detail-reading-progress"),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (userRatingAvailable || detail.cawpileRatingAvailable) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (userRatingAvailable) {
                                BookRatingStarsSummary(
                                    rating = displayedUserRating,
                                    supportsHalfStars = detail.userRatingSupportsHalfStars,
                                    enabled = !state.isOfflineSnapshot && !isUserRatingUpdating,
                                    onClick = {
                                        ratingDraft = displayedUserRating
                                        showRatingDialog = true
                                    }
                                )
                            } else if (detail.cawpileRatingAvailable) {
                                TextButton(
                                    onClick = {
                                        returnToRatingDialogAfterCawpile = false
                                        showCawpileSheet = true
                                    },
                                    enabled = !state.isOfflineSnapshot && !isUserRatingUpdating,
                                    modifier = Modifier.testTag("book-detail-cawpile-button")
                                ) {
                                    Text(stringResource(R.string.browse_cawpile_button), maxLines = 1)
                                }
                            }
                        }
                        if (showRatingDialog) {
                        AlertDialog(
                            onDismissRequest = { showRatingDialog = false },
                            title = { Text(stringResource(R.string.browse_rating)) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BookUserRatingStars(
                                        rating = ratingDraft,
                                        supportsHalfStars = detail.userRatingSupportsHalfStars,
                                        enabled = !isUserRatingUpdating,
                                        onRatingSelected = { star ->
                                            ratingDraft = nextBookRatingForStar(
                                                current = ratingDraft,
                                                star = star,
                                                supportsHalfStars = detail.userRatingSupportsHalfStars
                                            )
                                        }
                                    )
                                    if (detail.cawpileRatingAvailable) {
                                        TextButton(
                                            onClick = {
                                                returnToRatingDialogAfterCawpile = true
                                                showRatingDialog = false
                                                showCawpileSheet = true
                                            },
                                            enabled = !state.isOfflineSnapshot && !isUserRatingUpdating,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("book-detail-cawpile-button")
                                        ) {
                                            CawpileRatingButtonLabel(rating = displayedCawpile)
                                        }
                                    }
                                }
                            },
                                confirmButton = {
                                    TextButton(
                                        onClick = {
                                            val requestedRating = ratingDraft
                                            val previousRating = displayedUserRating
                                            showRatingDialog = false
                                            if (requestedRating != previousRating) {
                                                displayedUserRating = requestedRating
                                                isUserRatingUpdating = true
                                                userRatingScope.launch {
                                                    try {
                                                        val authoritativeDetail = onBookUserRatingChange(
                                                            displayBook,
                                                            requestedRating
                                                        )
                                                        displayedUserRating = if (authoritativeDetail == null) {
                                                            previousRating
                                                        } else {
                                                            authoritativeDetail.userRating
                                                        }
                                                        authoritativeDetail?.let {
                                                            displayedCawpile = it.cawpile
                                                        }
                                                    } catch (error: CancellationException) {
                                                        displayedUserRating = previousRating
                                                        throw error
                                                    } finally {
                                                        isUserRatingUpdating = false
                                                    }
                                                }
                                            }
                                        },
                                        enabled = !isUserRatingUpdating,
                                        modifier = Modifier.testTag("book-detail-rating-done")
                                    ) {
                                        Text(stringResource(R.string.browse_done))
                                    }
                                },
                                modifier = Modifier.testTag("book-detail-rating-dialog")
                            )
                        }
                        if (showCawpileSheet && detail.cawpileRatingAvailable) {
                            ModalBottomSheet(
                                onDismissRequest = { dismissCawpileSheet() },
                                modifier = Modifier.testTag("book-detail-cawpile-sheet")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 720.dp)
                                        .verticalScroll(rememberScrollState())
                                        .padding(bottom = 24.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = { dismissCawpileSheet() },
                                            modifier = Modifier.testTag("book-detail-cawpile-back")
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = stringResource(
                                                    if (returnToRatingDialogAfterCawpile) {
                                                        R.string.browse_cawpile_back_to_rating
                                                    } else {
                                                        R.string.browse_back
                                                    }
                                                )
                                            )
                                        }
                                        Text(
                                            text = stringResource(R.string.browse_cawpile_sheet_title),
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.titleLarge,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(Modifier.size(48.dp))
                                    }
                                    CawpileRatingEditor(
                                        current = displayedCawpile,
                                        supportsHalfStarConversion = detail.cawpileSupportsHalfStarConversion,
                                        enabled = !state.isOfflineSnapshot && !isUserRatingUpdating,
                                        onSave = { rating ->
                                            isUserRatingUpdating = true
                                            userRatingScope.launch {
                                                try {
                                                    val result = onBookCawpileChange(displayBook, rating)
                                                    if (result != null) {
                                                        displayedCawpile = result.cawpile
                                                        displayedUserRating = result.userRating
                                                        returnToRatingDialogAfterCawpile = false
                                                        showCawpileSheet = false
                                                    }
                                                } finally {
                                                    isUserRatingUpdating = false
                                                }
                                            }
                                        },
                                        onClear = {
                                            isUserRatingUpdating = true
                                            userRatingScope.launch {
                                                try {
                                                    val result = onClearBookCawpile(displayBook)
                                                    if (result != null) {
                                                        displayedCawpile = null
                                                        displayedUserRating = result.userRating
                                                        returnToRatingDialogAfterCawpile = false
                                                        showCawpileSheet = false
                                                    }
                                                } finally {
                                                    isUserRatingUpdating = false
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    displayBook.seriesName?.let { seriesName ->
                        val openSeriesDescription = stringResource(
                            R.string.browse_open_series,
                            seriesName
                        )
                        val seriesLabel = displayBook.seriesIndex?.let { index ->
                            stringResource(
                                R.string.browse_series_label_with_index,
                                seriesName,
                                formatSeriesIndex(index)
                            )
                        } ?: seriesName
                        OrbitEyebrow(
                            text = if (seriesDetailAvailable && seriesKey != null) {
                                stringResource(R.string.browse_series_label_link, seriesLabel)
                            } else {
                                seriesLabel
                            },
                            modifier = if (seriesDetailAvailable && seriesKey != null) {
                                Modifier
                                    .clickable { onSeriesSelected(seriesKey) }
                                    .semantics {
                                        contentDescription = openSeriesDescription
                                    }
                            } else {
                                Modifier
                            }
                        )
                    }
                    displayBook.seriesIndex?.let { index ->
                        Text(
                            stringResource(R.string.browse_book_number, formatSeriesIndex(index)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ExpandableBookTitle(displayBook.title)
                    detail.subtitle?.let {
                        Text(it, style = MaterialTheme.typography.titleMedium)
                    }
                    displayBook.author?.let { authorName ->
                        val openAuthorDescription = stringResource(
                            R.string.browse_open_author,
                            authorName
                        )
                        Text(
                            text = stringResource(R.string.browse_by_authors, authorName),
                            modifier = Modifier
                                .clickable { onAuthorSelected(authorName) }
                                .semantics { contentDescription = openAuthorDescription },
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    detail.narrators.takeIf { it.isNotEmpty() }?.let {
                        Text(
                            stringResource(R.string.browse_narrated_by, it.joinToString()),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        bookDetailIdentityStatus(
                            displayBook,
                            state.isOfflineSnapshot,
                            selectedGroupProgress,
                            isDownloading
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    selectedGroupProgress?.takeIf { selectedGroupIsMultipart }?.let { progress ->
                        Text(
                            bookDetailGroupProgressLabel(progress),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("book-detail-group-progress")
                        )
                    }
                }
            }
        }
        if (availableFilesForPresentation.isNotEmpty()) {
            item {
                BookDetailAvailableFileSummary(
                    options = availableFilesForPresentation,
                    selectedFileId = selectedFileId,
                    onOpenSheet = { showAvailableFileSheet = true },
                    onOpenEpubImageLibrary = if (shouldShowEpubImageLibrary(displayBook)) {
                        { openEpubImageLibrary(allowRemoteCache = false) }
                    } else {
                        null
                    }
                )
            }
        } else if (fileLoadState == BookDetailFileLoadState.LOADING) {
            item {
                BookDetailAvailableFilePlaceholder(loading = true)
            }
        } else if (fileLoadState == BookDetailFileLoadState.FAILED) {
            item {
                BookDetailAvailableFilePlaceholder(loading = false)
            }
        }
        item {
            val actionState = bookDetailActionState(
                isDownloaded = selectedGroupProgress?.state == AvailableFileGroupDownloadState.COMPLETE ||
                    (selectedGroupProgress == null && displayBook.isDownloaded),
                isDownloading = isDownloading,
                downloadFailed = groupDownloadFailed || downloadFailed,
                isPartial = selectedGroupProgress?.state == AvailableFileGroupDownloadState.PARTIAL,
                permissionDenied = groupPermissionDenied || permissionDenied,
                hasDownloadUpdate = displayBook.hasDownloadUpdate,
                isOfflineSnapshot = state.isOfflineSnapshot,
                isServerMissing = displayBook.isServerMissing
            )
            var showActionMenu by rememberSaveable(displayBook.id) { mutableStateOf(false) }
            var showStatusMenu by rememberSaveable(displayBook.id) { mutableStateOf(false) }
            val canOpen = !isDownloading && !unavailableOffline && !displayBook.isServerMissing
            Column(
                modifier = Modifier.fillMaxWidth().testTag("book-detail-actions"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val primaryLabel = stringResource(bookDetailPrimaryActionLabelRes(displayBook))
                Row(
                    modifier = Modifier.fillMaxWidth().testTag("book-detail-action-row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Button(
                        onClick = { onRead(displayBook) }, enabled = canOpen,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .testTag("book-detail-primary-action")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(primaryLabel, maxLines = 1)
                    }
                    IconButton(
                        onClick = { onPreview(displayBook) },
                        enabled = canOpen,
                        modifier = Modifier.testTag("book-detail-preview")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = stringResource(R.string.browse_preview))
                    }
                    actionState.inlineTransfer?.let { transfer ->
                        val cancel = transfer == BookDetailInlineTransfer.CANCEL_DOWNLOAD
                        IconButton(
                            onClick = { if (cancel) cancelSelectedGroupDownloads() else onDownload(displayBook) },
                            enabled = cancel || (fileId != null && !state.isOfflineSnapshot),
                            modifier = Modifier.testTag("book-detail-download")
                        ) {
                            Icon(
                                if (cancel) Icons.Default.Close else Icons.Default.Download,
                                contentDescription = stringResource(transfer.descriptionRes)
                            )
                        }
                    }
                    if (readingStatusOptions.isNotEmpty()) {
                        Box {
                            IconButton(
                                onClick = { showStatusMenu = true },
                                enabled = !state.isOfflineSnapshot,
                                modifier = Modifier.testTag("book-detail-mark-as")
                            ) {
                                Icon(Icons.Default.DoneAll, contentDescription = stringResource(R.string.browse_mark_as))
                            }
                            BookDetailReadingStatusMenu(
                                expanded = showStatusMenu,
                                currentStatus = displayBook.readStatus,
                                options = readingStatusOptions,
                                onDismissRequest = { showStatusMenu = false },
                                onStatusSelected = { status ->
                                    showStatusMenu = false
                                    onMarkAsStatus?.invoke(displayBook, status)
                                }
                            )
                        }
                    }
                    if (showSessionHistoryButton) {
                        IconButton(
                            onClick = { showSessionHistory = true },
                            modifier = Modifier.testTag("book-detail-session-history")
                        ) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = stringResource(R.string.browse_cd_session_history)
                            )
                        }
                    }
                    if (actionState.hasFixedOverflow) {
                        if (actionState.showDeleteLocalDirectly) {
                            IconButton(
                                onClick = { requestLocalFileDeletion() },
                                modifier = Modifier.testTag("book-detail-delete-local")
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.browse_delete_local)
                                )
                            }
                        } else Box {
                            IconButton(onClick = { showActionMenu = true }, modifier = Modifier.testTag("book-detail-more")) {
                                Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.browse_more_book_actions))
                            }
                            DropdownMenu(expanded = showActionMenu, onDismissRequest = { showActionMenu = false }) {
                                actionState.overflowTransferRes?.let { label ->
                                    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                                        showActionMenu = false
                                        if (actionState.overflowTransferIsCancel) cancelSelectedGroupDownloads() else onDownload(displayBook)
                                    })
                                }
                                if (actionState.showDeleteLocal) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.browse_delete_local)) }, onClick = {
                                        showActionMenu = false
                                        requestLocalFileDeletion()
                                    })
                                }
                            }
                        }
                    }
                }
                if (isDownloading) {
                    BookDetailDownloadProgress(
                        displayBook = displayBook,
                        downloadProgress = downloadProgress,
                        selectedGroupIsMultipart = selectedGroupIsMultipart
                    )
                } else if (downloadFailed) {
                    Text(
                        if (displayBook.isDownloaded) {
                            stringResource(R.string.browse_update_failed)
                        } else {
                            stringResource(R.string.browse_download_failed_hint)
                        },
                        modifier = Modifier.testTag("book-download-status"),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        if (seriesNeighbors.total > 1) {
            item {
                SeriesNeighborNavigation(
                    seriesName = displayBook.seriesName
                        ?: stringResource(R.string.browse_series),
                    neighbors = seriesNeighbors,
                    onBookSelected = onSeriesNeighborSelected
                )
            }
        }

        detail.synopsis?.takeIf { it.isNotBlank() }?.let { synopsis ->
            item {
                ExpandableDescription(
                    stringResource(R.string.browse_synopsis),
                    plainText(synopsis)
                )
            }
        }
        if (detail.providerIds.isNotEmpty()) {
            item { BookDetailProviderLinks(detail.providerIds) }
        }
        if (otherVersions.isNotEmpty()) {
            item {
                BookDetailOtherVersions(
                    versions = otherVersions,
                    libraryNamesById = libraryNamesById,
                    coverLoader = coverLoader,
                    onBookSelected = onBookSelected,
                    onDeleteLocalCopy = onDeleteLocalCopy
                )
            }
        }
        if (detail.genres.isNotEmpty()) {
            item {
                DetailLabelGroup(
                    title = stringResource(R.string.browse_genres),
                    labels = detail.genres,
                    onLabelClick = onGenreSelected
                )
            }
        }
        if (detail.tags.isNotEmpty()) {
            item {
                DetailLabelGroup(
                    title = stringResource(R.string.browse_tags),
                    labels = detail.tags,
                    collapsible = true,
                    initiallyCollapsed = true
                )
            }
        }
        if (publicationMetadata.isNotEmpty() || identifierMetadata.isNotEmpty() || fileMetadata.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider()
                    Text(
                        stringResource(R.string.browse_book_details),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    if (publicationMetadata.isNotEmpty()) {
                        DetailMetadataGroup(
                            stringResource(R.string.browse_publication),
                            publicationMetadata
                        )
                    }
                    if (identifierMetadata.isNotEmpty()) {
                        DetailMetadataGroup(
                            stringResource(R.string.browse_identifiers),
                            identifierMetadata
                        )
                    }
                    if (fileMetadata.isNotEmpty()) {
                        DetailMetadataGroup(
                            stringResource(R.string.browse_library_and_file),
                            fileMetadata
                        )
                    }
                }
            }
        }
    }
    }
    if (showEpubRemoteConsent) {
        AlertDialog(
            onDismissRequest = { showEpubRemoteConsent = false },
            title = { Text(stringResource(R.string.browse_download_for_image_library_title)) },
            text = {
                Text(stringResource(R.string.browse_image_library_consent_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEpubRemoteConsent = false
                        onDownloadForEpubImageLibrary(displayBook) { downloadedBook ->
                            openEpubImageLibrary(
                                bookToOpen = downloadedBook,
                                allowRemoteCache = false
                            )
                        }
                    }
                ) {
                    Text(stringResource(R.string.browse_yes_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEpubRemoteConsent = false }) {
                    Text(stringResource(R.string.browse_no))
                }
            }
        )
    }
    epubImageLibraryMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { epubImageLibraryMessage = null },
            title = { Text(stringResource(R.string.browse_image_library_unavailable)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { epubImageLibraryMessage = null }) {
                    Text(stringResource(R.string.common_close))
                }
            }
        )
    }
    if (showEpubImageLibrary) {
        epubImageCatalog?.let { catalog ->
            EpubImageLibraryViewer(
                title = displayBook.title,
                catalog = catalog,
                onDismiss = {
                    showEpubImageLibrary = false
                    epubImageCatalog = null
                }
            )
        }
    }
    if (showAvailableFileSheet && availableFilesForPresentation.size > 1) {
        BookDetailAvailableFileSheet(
            options = availableFilesForPresentation,
            selectedFileId = selectedFileId,
            onFileSelected = {
                hasAppliedInitialFileSelection = true
                selectedFileId = it
            },
            onGroupLongPressed = { fileDetailsGroupKey = it.key },
            onDismissRequest = { showAvailableFileSheet = false }
        )
    }
    if (showLocalDeleteFilePicker) {
        BookDetailLocalFileSelectionDialog(
            options = localDeleteOptions,
            onDismissRequest = { showLocalDeleteFilePicker = false },
            onConfirm = { selectedBooks ->
                showLocalDeleteFilePicker = false
                if (selectedBooks.isEmpty()) return@BookDetailLocalFileSelectionDialog
                if (appPreferences.confirmDeleteLocalCopy) {
                    pendingLocalDeleteFiles = selectedBooks
                } else {
                    selectedBooks.forEach(onDeleteSingleLocalCopy)
                }
            }
        )
    }
    pendingLocalDeleteFiles?.let { books ->
        AlertDialog(
            onDismissRequest = { pendingLocalDeleteFiles = null },
            title = {
                Text(
                    if (books.size == 1) {
                        stringResource(R.string.browse_delete_local_copy_title)
                    } else {
                        stringResource(R.string.browse_delete_local_copies_title, books.size)
                    }
                )
            },
            text = {
                Text(
                    stringResource(
                        if (books.size == 1) {
                            R.string.browse_delete_file_full_message
                        } else {
                            R.string.browse_delete_files_full_message
                        }
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingLocalDeleteFiles = null
                        books.forEach(onDeleteSingleLocalCopy)
                    },
                    modifier = Modifier.testTag("confirm-delete-book-detail-local-files")
                ) { Text(stringResource(R.string.browse_delete_local)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingLocalDeleteFiles = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
    fileDetailsGroupKey?.let { key ->
        availableFilesForPresentation.let { options ->
            availableFileGroups(options).firstOrNull { it.key == key }?.let { group ->
                BookDetailAvailableFileDetails(
                    group = group,
                    onDownload = onDownloadSingleFile,
                    onDeleteLocalCopy = onDeleteSingleLocalCopy,
                    downloadingFileIds = state.downloadingFileIds,
                    queuedDownloadFileIds = state.queuedDownloadFileIds,
                    isOffline = state.isOfflineSnapshot,
                    onDismissRequest = { fileDetailsGroupKey = null }
                )
            }
        }
    }
    if (showSessionHistory) {
        Dialog(
            onDismissRequest = { showSessionHistory = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = 680.dp)
            ) {
                if (displayBook.mediaKind == MediaKind.AUDIO) {
                    AudiobookSessionHistory(
                        bookTitle = displayBook.title,
                        events = sessionHistory,
                        isLoadingServerReadingHistory = isLoadingServerReadingHistory,
                        serverReadingSessions = serverReadingSessions,
                        serverReadingAttempts = serverReadingAttempts,
                        onEventClick = { event ->
                            showSessionHistory = false
                            onSessionHistoryEntryClick(displayBook.copy(fileId = event.fileId), event.positionMs)
                        },
                        onClearClick = { showClearSessionHistory = true },
                        onCloseClick = { showSessionHistory = false }
                    )
                } else {
                    BookReadingSessionHistory(
                        bookTitle = displayBook.title,
                        events = localReadingSessions,
                        isLoadingServerReadingHistory = isLoadingServerReadingHistory,
                        serverReadingSessions = serverReadingSessions,
                        serverReadingAttempts = serverReadingAttempts,
                        onCloseClick = { showSessionHistory = false }
                    )
                }
            }
        }
    }
    if (showClearSessionHistory) {
        AlertDialog(
            onDismissRequest = { showClearSessionHistory = false },
            title = { Text(stringResource(R.string.browse_clear_session_history_title)) },
            text = { Text(stringResource(R.string.browse_clear_session_history_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearSessionHistory = false
                        sessionHistory = emptyList()
                        onClearSessionHistory(displayBook.copy(fileId = null))
                    }
                ) {
                    Text(stringResource(R.string.browse_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearSessionHistory = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
private fun BookReadingSessionHistory(
    bookTitle: String,
    events: List<LocalReadingSessionEvent>,
    isLoadingServerReadingHistory: Boolean,
    serverReadingSessions: BookReadingSessionsResult?,
    serverReadingAttempts: ReadingAttemptsResult?,
    onCloseClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag("book-reading-session-history"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp, 20.dp, 20.dp, 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.browse_session_history), style = MaterialTheme.typography.titleLarge)
                Text(bookTitle, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onCloseClick, modifier = Modifier.testTag("book-reading-session-history-close")) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.browse_close_session_history))
            }
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 8.dp, 20.dp, 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth().testTag("local-reading-history")) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.browse_local_reading_history), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.browse_local_reading_history_summary), style = MaterialTheme.typography.bodySmall)
                    if (events.isEmpty()) {
                        Text(stringResource(R.string.browse_no_local_reading_history))
                    } else {
                        events.forEachIndexed { index, event ->
                            ListItem(
                                modifier = Modifier.testTag("local-reading-history-event-$index"),
                                headlineContent = {
                                    Text(stringResource(R.string.browse_reading_session, formatServerReadingDuration(event.durationSeconds)))
                                },
                                supportingContent = {
                                    Text(
                                        listOfNotNull(
                                            "${formatSessionHistoryTimestamp(event.startedAtMillis)} – ${formatSessionHistoryTimestamp(event.endedAtMillis)}",
                                            event.progressDelta?.let { stringResource(R.string.browse_progress_change, formatServerProgress(it)) },
                                            event.endProgress?.let { stringResource(R.string.browse_ended_at, formatServerProgress(it)) }
                                        ).joinToString(" · ")
                                    )
                                }
                            )
                        }
                    }
                }
            }
            ServerReadingHistorySection(
                isLoading = isLoadingServerReadingHistory,
                sessions = serverReadingSessions,
                attempts = serverReadingAttempts
            )
        }
    }
}

@Composable
internal fun AudiobookSessionHistory(
    bookTitle: String,
    events: List<AudiobookSessionEvent>,
    isLoadingServerReadingHistory: Boolean,
    serverReadingSessions: BookReadingSessionsResult?,
    serverReadingAttempts: ReadingAttemptsResult?,
    onEventClick: (AudiobookSessionEvent) -> Unit,
    onClearClick: () -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("audiobook-session-history"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp, 20.dp, 20.dp, 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.browse_session_history), style = MaterialTheme.typography.titleLarge)
                Text(
                    bookTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onClearClick) {
                Text(stringResource(R.string.browse_clear))
            }
            IconButton(
                onClick = onCloseClick,
                modifier = Modifier.testTag("audiobook-session-history-close")
            ) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.browse_close_session_history))
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(20.dp, 8.dp, 20.dp, 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LocalListeningHistorySection(
                events = events,
                onEventClick = onEventClick
            )
            ServerReadingHistorySection(
                isLoading = isLoadingServerReadingHistory,
                sessions = serverReadingSessions,
                attempts = serverReadingAttempts
            )
        }
    }
}

@Composable
private fun LocalListeningHistorySection(
    events: List<AudiobookSessionEvent>,
    onEventClick: (AudiobookSessionEvent) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local-listening-history")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .testTag("local-listening-history-header"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.browse_local_listening_history),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) {
                        stringResource(R.string.browse_collapse_local_history)
                    } else {
                        stringResource(R.string.browse_expand_local_history)
                    }
                )
            }
            if (expanded) {
                Text(
                    stringResource(R.string.browse_local_history_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (events.isEmpty()) {
                    Text(stringResource(R.string.browse_no_local_history), style = MaterialTheme.typography.bodyMedium)
                } else {
                    events.forEachIndexed { index, event ->
                        ListItem(
                            modifier = Modifier
                                .clickable { onEventClick(event) }
                                .testTag("audiobook-session-history-event-$index"),
                            headlineContent = {
                                Text(
                                    if (event.type == AudiobookSessionEventType.PLAY) {
                                        stringResource(R.string.browse_played)
                                    } else {
                                        stringResource(R.string.browse_paused)
                                    }
                                )
                            },
                            supportingContent = {
                                Text(
                                    "${formatSessionHistoryTimestamp(event.occurredAtMillis)} · " +
                                        formatDetailDuration(event.positionMs / 1000L)
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerReadingHistorySection(
    isLoading: Boolean,
    sessions: BookReadingSessionsResult?,
    attempts: ReadingAttemptsResult?
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("server-reading-history")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .testTag("server-reading-history-header"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.browse_server_reading_history),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) {
                        stringResource(R.string.browse_collapse_server_history)
                    } else {
                        stringResource(R.string.browse_expand_server_history)
                    }
                )
            }
            if (expanded) {
                Text(
                    stringResource(R.string.browse_server_history_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                when {
                    isLoading -> Text(stringResource(R.string.browse_loading_server_history), style = MaterialTheme.typography.bodyMedium)
                    sessions?.status == ServerReadingHistoryStatus.UNSUPPORTED &&
                        attempts?.status == ServerReadingHistoryStatus.UNSUPPORTED ->
                        Text(stringResource(R.string.browse_server_history_unsupported), style = MaterialTheme.typography.bodyMedium)
                    sessions?.status == ServerReadingHistoryStatus.ERROR &&
                        attempts?.status == ServerReadingHistoryStatus.ERROR ->
                        Text(stringResource(R.string.browse_server_history_failed), style = MaterialTheme.typography.bodyMedium)
                    sessions?.items.isNullOrEmpty() && attempts?.items.isNullOrEmpty() ->
                        Text(stringResource(R.string.browse_no_server_history), style = MaterialTheme.typography.bodyMedium)
                    else -> {
                        sessions?.items.orEmpty().forEach { session ->
                            ListItem(
                                headlineContent = {
                                    val sessionDuration =
                                        formatServerReadingDuration(session.durationSeconds)
                                    Text(
                                        stringResource(
                                            R.string.browse_reading_session,
                                            sessionDuration
                                        )
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        listOfNotNull(
                                            formatServerDateRange(session.startedAt, session.endedAt),
                                            session.progressDelta?.let {
                                                stringResource(
                                                    R.string.browse_progress_change,
                                                    formatServerProgress(it)
                                                )
                                            },
                                            session.endProgress?.let {
                                                stringResource(
                                                    R.string.browse_ended_at,
                                                    formatServerProgress(it)
                                                )
                                            },
                                            session.format,
                                            session.source
                                        ).joinToString(" · ")
                                    )
                                }
                            )
                        }
                        attempts?.items.orEmpty().forEach { attempt ->
                            ListItem(
                                headlineContent = {
                                    val outcomeLabel =
                                        formatReadingAttemptOutcome(attempt.outcome)
                                    Text(
                                        stringResource(
                                            R.string.browse_reading_attempt,
                                            outcomeLabel
                                        )
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        listOfNotNull(
                                            formatServerDateRange(attempt.startedOn, attempt.endedOn),
                                            attempt.totalSessions?.let {
                                                stringResource(
                                                    R.string.browse_sessions_count,
                                                    it
                                                )
                                            },
                                            attempt.totalSeconds?.let { formatServerReadingDuration(it) },
                                            attempt.origin
                                        ).joinToString(" · ")
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun formatServerReadingDuration(seconds: Long?): String =
    seconds?.takeIf { it >= 0 }?.let(::formatDetailDuration)
        ?: stringResource(R.string.browse_duration_unavailable)

private fun formatServerProgress(progress: Double): String =
    "${"%.1f".format(Locale.US, progress.coerceIn(0.0, 100.0))}%"

private fun formatServerDateRange(start: String?, end: String?): String? =
    listOfNotNull(start?.takeIf { it.isNotBlank() }, end?.takeIf { it.isNotBlank() })
        .takeIf { it.isNotEmpty() }
        ?.joinToString(" → ")

@Composable
private fun formatReadingAttemptOutcome(outcome: ReadingAttemptOutcome?): String = when (outcome) {
    null -> stringResource(R.string.browse_in_progress)
    ReadingAttemptOutcome.COMPLETED -> stringResource(R.string.browse_completed)
    ReadingAttemptOutcome.SKIMMED -> stringResource(R.string.browse_skimmed)
    ReadingAttemptOutcome.ABANDONED -> stringResource(R.string.browse_abandoned)
}

private fun formatSessionHistoryTimestamp(timestampMillis: Long): String =
    SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault()).format(Date(timestampMillis))

@Composable
internal fun CawpileRatingButtonLabel(rating: CawpileRating?) {
    val label = stringResource(R.string.browse_cawpile_button)
    val text = rating?.let {
        stringResource(R.string.browse_cawpile_button_with_score, label, it.score)
    } ?: label
    Text(text = text, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun CawpileRatingEditor(
    current: CawpileRating?,
    supportsHalfStarConversion: Boolean,
    enabled: Boolean,
    onSave: (CawpileRating) -> Unit,
    onClear: () -> Unit
) {
    var variant by remember(current?.variant) {
        mutableStateOf(current?.variant ?: CawpileVariant.FICTION)
    }
    var values by remember(current) {
        mutableStateOf(
            current?.scores?.let { listOf<Int?>(it.c, it.a, it.w, it.p, it.i, it.l, it.e) }
                ?: List(7) { null }
        )
    }
    var confirmClear by remember { mutableStateOf(false) }
    var expandedScoreCategory by remember { mutableStateOf<Int?>(null) }
    val labels = if (variant == CawpileVariant.FICTION) {
        listOf(
            R.string.browse_cawpile_characters,
            R.string.browse_cawpile_atmosphere,
            R.string.browse_cawpile_writing,
            R.string.browse_cawpile_plot,
            R.string.browse_cawpile_intrigue,
            R.string.browse_cawpile_logic,
            R.string.browse_cawpile_enjoyment
        )
    } else {
        listOf(
            R.string.browse_cawpile_credibility,
            R.string.browse_cawpile_accuracy,
            R.string.browse_cawpile_writing,
            R.string.browse_cawpile_presentation,
            R.string.browse_cawpile_interest,
            R.string.browse_cawpile_logic,
            R.string.browse_cawpile_enjoyment
        )
    }
    val scores = values.takeIf { it.all { score -> score != null } }?.map { requireNotNull(it) }
        ?.let { CawpileScores(it[0], it[1], it[2], it[3], it[4], it[5], it[6]) }
    val rating = scores?.let { CawpileRating(variant, it) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .testTag("book-detail-cawpile-editor"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = variant == CawpileVariant.FICTION,
                onClick = { variant = CawpileVariant.FICTION },
                label = { Text(stringResource(R.string.browse_cawpile_variant_fiction)) },
                enabled = enabled,
                modifier = Modifier.testTag("book-detail-cawpile-fiction")
            )
            FilterChip(
                selected = variant == CawpileVariant.NONFICTION,
                onClick = { variant = CawpileVariant.NONFICTION },
                label = { Text(stringResource(R.string.browse_cawpile_variant_nonfiction)) },
                enabled = enabled,
                modifier = Modifier.testTag("book-detail-cawpile-nonfiction")
            )
        }
        labels.forEachIndexed { index, label ->
            val chooseScoreDescription = stringResource(
                R.string.browse_cawpile_select_score,
                stringResource(label)
            )
            val scoreStateDescription = values[index]?.let { score ->
                stringResource(R.string.browse_cawpile_score_value, score)
            } ?: stringResource(R.string.browse_cawpile_score_unscored)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("book-detail-cawpile-row-$index"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
                Box {
                    TextButton(
                        onClick = {
                            expandedScoreCategory = if (expandedScoreCategory == index) null else index
                        },
                        enabled = enabled,
                        modifier = Modifier
                            .testTag("book-detail-cawpile-select-$index")
                            .semantics {
                                contentDescription = chooseScoreDescription
                                stateDescription = scoreStateDescription
                            }
                    ) {
                        Text(values[index]?.toString() ?: "0")
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = expandedScoreCategory == index,
                        onDismissRequest = { expandedScoreCategory = null },
                        modifier = Modifier.heightIn(max = 480.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.browse_cawpile_score_zero)) },
                            onClick = {
                                values = values.toMutableList().also { it[index] = null }
                                expandedScoreCategory = null
                            },
                            enabled = enabled,
                            modifier = Modifier.testTag("book-detail-cawpile-option-$index-0")
                        )
                        (1..10).forEach { score ->
                            DropdownMenuItem(
                                text = { Text(score.toString()) },
                                onClick = {
                                    values = values.toMutableList().also { it[index] = score }
                                    expandedScoreCategory = null
                                },
                                enabled = enabled,
                                modifier = Modifier.testTag("book-detail-cawpile-option-$index-$score")
                            )
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.browse_cawpile_scored_count, values.count { it != null }),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            text = if (rating == null) stringResource(R.string.browse_cawpile_score_all)
            else stringResource(
                R.string.browse_cawpile_score_summary,
                rating.score,
                rating.derivedStars(supportsHalfStarConversion)
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { rating?.let(onSave) }, enabled = enabled && rating != null, modifier = Modifier.testTag("book-detail-cawpile-save")) {
                Text(stringResource(R.string.browse_cawpile_save))
            }
            TextButton(
                onClick = { confirmClear = true },
                enabled = enabled && current != null,
                modifier = Modifier.testTag("book-detail-cawpile-clear")
            ) {
                Text(stringResource(R.string.browse_cawpile_clear))
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            text = { Text(stringResource(R.string.browse_cawpile_clear_confirm)) },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClear() }) {
                    Text(stringResource(R.string.browse_cawpile_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(android.R.string.cancel)) }
            },
            modifier = Modifier.testTag("book-detail-cawpile-clear-confirm")
        )
    }
}

@Composable
private fun BookRatingStarsSummary(
    rating: Double?,
    supportsHalfStars: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val description = rating?.let { value ->
        stringResource(R.string.browse_rating_value, formatBookRatingValue(value))
    } ?: stringResource(R.string.browse_rate)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("book-detail-rating-stars")
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        (1..5).forEach { star ->
            val halfSelected = supportsHalfStars && rating == star - 0.5
            val fullSelected = rating != null && rating >= star
            Icon(
                imageVector = when {
                    halfSelected -> Icons.Filled.StarHalf
                    fullSelected -> Icons.Filled.Star
                    else -> Icons.Outlined.StarBorder
                },
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .testTag("book-detail-rating-preview-star-$star"),
                tint = if (halfSelected || fullSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

private fun formatBookRatingValue(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.1f", value)

@Composable
private fun BookUserRatingStars(
    rating: Double?,
    supportsHalfStars: Boolean,
    enabled: Boolean,
    onRatingSelected: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("book-detail-user-rating"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        (1..5).forEach { star ->
            val halfSelected = supportsHalfStars && rating == star - 0.5
            val fullSelected = rating != null && rating >= star
            val nextRating = nextBookRatingForStar(
                current = rating,
                star = star,
                supportsHalfStars = supportsHalfStars
            )
            val description = if (nextRating == null) {
                stringResource(R.string.browse_clear_star_rating, star.toString())
            } else {
                stringResource(R.string.browse_set_star_rating, formatBookRatingValue(nextRating))
            }
            val ratingStateDescription = stringResource(
                if (halfSelected) R.string.browse_half_selected
                else if (fullSelected) R.string.browse_selected
                else R.string.browse_not_selected
            )
            IconButton(
                onClick = { onRatingSelected(star) },
                enabled = enabled,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("book-detail-rating-star-$star")
                    .semantics {
                        contentDescription = description
                        stateDescription = ratingStateDescription
                    }
            ) {
                Icon(
                    imageVector = when {
                        halfSelected -> Icons.Filled.StarHalf
                        fullSelected -> Icons.Filled.Star
                        else -> Icons.Outlined.StarBorder
                    },
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = if (halfSelected || fullSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

private fun availableFileType(option: BookFileOption?, label: AvailableFileLabel?): String =
    option?.filename
        ?.substringAfterLast('.', missingDelimiterValue = "")
        ?.takeIf { it.isNotBlank() }
        ?.uppercase(Locale.US)
        ?: label?.title?.substringBefore(" · ")
        ?: "FILE"

private fun availableFilename(option: BookFileOption?, label: AvailableFileLabel?): String =
    option?.filename?.takeIf { it.isNotBlank() }
        ?: label?.title?.substringAfter(" · ", "Unknown file")
        ?: "Unknown file"

internal fun availableFileSummaryName(
    option: BookFileOption?,
    label: AvailableFileLabel?,
    group: AvailableFileGroup?
): String = group?.takeIf { it.options.size > 1 }?.groupName
    ?: availableFilename(option, label)

@Composable
private fun availableFileMetadata(option: BookFileOption?, label: AvailableFileLabel?): String {
    val parts = mutableListOf<String>()
    label?.metadata?.takeIf { it.isNotBlank() }?.let { value ->
        val segments = value.split(" · ")
        parts.add(
            if (segments.size > 1) {
                "${segments.drop(1).joinToString(" · ")} · ${segments.first()}"
            } else {
                value
            }
        )
    }
    option?.localPath?.takeIf(String::isNotBlank)?.let { localPath ->
        parts.add(
            stringResource(
                if (localPath.isContentLocator()) {
                    R.string.browse_downloaded_to_sd_card
                } else {
                    R.string.browse_available_offline
                }
            )
        )
    }
    return parts.joinToString(" · ")
}

@Composable
private fun availableFileLabelsLocalized(
    options: List<BookFileOption>
): Map<String, AvailableFileLabel> {
    val unknownFormat = stringResource(availableFileUnknownFormatRes())
    val unnamedFile = stringResource(availableFileUnnamedRes())
    val sizeUnavailable = stringResource(availableFileSizeUnavailableRes())
    val baseLabels = LinkedHashMap<BookFileOption, AvailableFileLabel>()
    for (option in options) {
        val format = option.format
            ?.substringAfterLast('/')
            ?.uppercase(Locale.US)
            ?: unknownFormat
        val filename = option.filename?.takeIf { it.isNotBlank() } ?: unnamedFile
        val role = stringResource(availableFileRoleLabelRes(option.role))
        val size = option.sizeBytes?.let(::formatByteSize) ?: sizeUnavailable
        baseLabels[option] = AvailableFileLabel(
            title = "$format · $filename",
            metadata = "$role · $size"
        )
    }
    val duplicateKeys = baseLabels.values.groupingBy { it }.eachCount()
    val labels = LinkedHashMap<String, AvailableFileLabel>()
    for (option in options) {
        val fileId = option.fileId ?: continue
        val label = baseLabels.getValue(option)
        val title = if (duplicateKeys[label] == 1) {
            label.title
        } else {
            label.title + stringResource(
                availableFileDuplicateSuffixRes(),
                fileId.takeLast(6)
            )
        }
        labels[fileId] = label.copy(title = title)
    }
    return labels
}

@Composable
private fun availableFileGroupLabelLocalized(group: AvailableFileGroup): AvailableFileLabel {
    val option = group.options.firstOrNull()
    val format = option?.format
        ?.substringAfterLast('/')
        ?.uppercase(Locale.US)
        ?: option?.filename
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.takeIf { it.isNotBlank() }
            ?.uppercase(Locale.US)
        ?: stringResource(availableFileUnknownFormatRes())
    val count = group.options.size
    val countLabel = if (count == 1) {
        stringResource(availableFileCountOneRes())
    } else {
        stringResource(availableFileCountManyRes(), count)
    }
    val sizeLabel = group.totalSizeBytes?.let(::formatByteSize)
        ?: stringResource(availableFileSizeUnavailableRes())
    return AvailableFileLabel(
        title = "$format · ${group.groupName}",
        metadata = "$countLabel · $sizeLabel"
    )
}

@Composable
private fun availableFilenameLocalized(
    option: BookFileOption?,
    label: AvailableFileLabel?
): String {
    val unknownName = stringResource(availableFileUnknownNameRes())
    val filename = option?.filename?.takeIf { it.isNotBlank() }
    if (filename != null) return filename
    val labelled = label?.title?.substringAfter(" · ", unknownName)
    return labelled ?: unknownName
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookDetailAvailableFileSummary(
    options: List<BookFileOption>,
    selectedFileId: String?,
    onOpenSheet: () -> Unit,
    onOpenEpubImageLibrary: (() -> Unit)? = null
) {
    val labels = availableFileLabelsLocalized(options)
    val groups = availableFileGroups(options)
    val selectedOption = options.firstOrNull { it.fileId == selectedFileId } ?: options.firstOrNull()
    val selectedGroup = groups.firstOrNull { group ->
        selectedOption?.fileId in group.options.map { it.fileId }
    }
    val selectedGroupLabel = selectedGroup
        ?.takeIf { it.options.size > 1 }
        ?.let { group -> availableFileGroupLabelLocalized(group) }
    val selectedLabel = selectedGroupLabel ?: selectedOption?.fileId?.let(labels::get)
    val selectedSummaryName = selectedGroup?.takeIf { it.options.size > 1 }?.groupName
        ?: availableFilenameLocalized(selectedOption, selectedLabel)
    val canChooseFile = options.size > 1

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Card(
            modifier = Modifier
                .weight(1f)
                .then(if (canChooseFile) Modifier.clickable(onClick = onOpenSheet) else Modifier)
                .testTag("book-detail-available-file"),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = availableFileType(selectedOption, selectedLabel),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("book-detail-available-file-format")
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedSummaryName,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(iterations = Int.MAX_VALUE)
                            .testTag("book-detail-available-file-name")
                    )
                    availableFileMetadata(selectedOption, selectedLabel).takeIf { it.isNotBlank() }?.let { value ->
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("book-detail-available-file-metadata")
                        )
                    }
                }
                if (canChooseFile) {
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = stringResource(R.string.browse_cd_choose_file)
                    )
                }
            }
        }
        if (selectedOption?.mediaKind == MediaKind.EPUB) {
            onOpenEpubImageLibrary?.let { onOpen ->
                IconButton(
                    onClick = onOpen,
                    modifier = Modifier.testTag("book-detail-image-library")
                ) {
                    Icon(
                        imageVector = Icons.Default.CollectionsBookmark,
                        contentDescription = stringResource(R.string.browse_cd_open_image_library)
                    )
                }
            }
        }
    }
}

@Composable
private fun BookDetailAvailableFilePlaceholder(loading: Boolean) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(
                if (loading) {
                    "book-detail-available-file-loading"
                } else {
                    "book-detail-available-file-unavailable"
                }
            ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerHighest,
                        MaterialTheme.shapes.small
                    )
            )
            Text(
                text = stringResource(
                    if (loading) {
                        R.string.browse_loading_book_details
                    } else {
                        R.string.browse_file_details_unavailable
                    }
                ),
                color = if (loading) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.error
                },
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun BookDetailAvailableFileSheet(
    options: List<BookFileOption>,
    selectedFileId: String?,
    onFileSelected: (String?) -> Unit,
    onGroupLongPressed: (AvailableFileGroup) -> Unit = {},
    onDismissRequest: () -> Unit
) {
    val labels = availableFileLabelsLocalized(options)
    val groups = availableFileGroups(options)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = Modifier.testTag("book-detail-available-file-sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            Text(
                stringResource(R.string.browse_available_files),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
            )
            HorizontalDivider()
            groups.forEachIndexed { index, group ->
                val option = group.options.first()
                val selectedOption = group.options.firstOrNull { it.fileId == selectedFileId }
                val selectedFile = selectedOption
                    ?: group.options.firstOrNull { it.role.equals("primary", ignoreCase = true) }
                    ?: option
                val label = selectedFile.fileId?.let(labels::get)
                val groupLabel = availableFileGroupLabelLocalized(group)
                val isSelected = selectedOption != null
                val title = if (group.options.size > 1) {
                    stringResource(
                        R.string.browse_file_group_entry_title,
                        availableFileType(option, option.fileId?.let(labels::get)),
                        group.options.size,
                        group.groupName
                    )
                } else {
                    availableFilenameLocalized(option, option.fileId?.let(labels::get))
                }
                val groupProgressDescription = if (group.options.size > 1) {
                    bookDetailGroupProgressLabel(availableFileGroupDownloadProgress(group))
                } else {
                    null
                }
                val singleFileMetadata = if (group.options.size <= 1) {
                    availableFileMetadata(selectedFile, label)
                } else {
                    ""
                }
                val metadata = buildList {
                    if (group.options.size > 1) {
                        add(
                            listOf(
                                groupLabel.metadata ?: group.groupName,
                                groupProgressDescription
                            ).joinToString(" · ")
                        )
                    } else {
                        group.groupingPath?.let(::add)
                        singleFileMetadata.takeIf { it.isNotBlank() }?.let(::add)
                    }
                }.joinToString(" · ")
                ListItem(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { onFileSelected(selectedFile.fileId) },
                            onLongClick = { onGroupLongPressed(group) }
                        )
                        .testTag("book-detail-available-file-group-${group.key}"),
                    leadingContent = {
                        Text(
                            text = availableFileType(option, label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .background(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = MaterialTheme.shapes.small
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    },
                    headlineContent = {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    supportingContent = {
                        Text(
                            text = metadata,
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (group.options.size > 1) {
                                IconButton(onClick = { onGroupLongPressed(group) }) {
                                    Icon(Icons.Default.Visibility, contentDescription = stringResource(R.string.browse_view_files))
                                }
                            }
                            if (isSelected) {
                                Icon(Icons.Default.CheckCircle, contentDescription = stringResource(R.string.browse_selected))
                            }
                        }
                    }
                )
                if (index < groups.lastIndex) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 24.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
internal fun singleFileDownloadBook(option: BookFileOption): BookSummary =
    option.book.copy(filename = option.filename ?: option.book.filename)

internal enum class GroupedFileAction(@StringRes val labelRes: Int) {
    DOWNLOAD(R.string.browse_not_downloaded),
    DOWNLOADING(R.string.browse_downloading),
    DELETE(R.string.browse_downloaded)
}

internal fun groupedFileAction(
    option: BookFileOption,
    downloadingFileIds: Set<String>,
    queuedDownloadFileIds: Set<String>
): GroupedFileAction = when {
    option.fileId in downloadingFileIds || option.fileId in queuedDownloadFileIds ->
        GroupedFileAction.DOWNLOADING
    !option.localPath.isNullOrBlank() -> GroupedFileAction.DELETE
    else -> GroupedFileAction.DOWNLOAD
}

internal fun localDeleteFileOptions(options: List<BookFileOption>): List<BookFileOption> =
    options.filter { option ->
        option.fileId != null && !option.book.localPath.isNullOrBlank()
    }

@Composable
internal fun BookDetailLocalFileSelectionDialog(
    options: List<BookFileOption>,
    loading: Boolean = false,
    onDismissRequest: () -> Unit,
    onConfirm: (List<BookSummary>) -> Unit
) {
    var selectedFileIds by remember(options) {
        mutableStateOf(options.mapNotNull { it.fileId }.toSet())
    }
    val selectedOptions = options.filter { it.fileId in selectedFileIds }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.browse_available_files)) },
        text = {
            Column {
                Text(
                    stringResource(
                        R.string.browse_files_selected,
                        selectedOptions.size,
                        options.size
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.testTag("book-detail-delete-file-picker-loading")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(options, key = { it.fileId ?: it.book.id }) { option ->
                        val fileId = option.fileId
                        val checked = fileId != null && fileId in selectedFileIds
                        val fileLabel = option.filename
                            ?: fileId
                            ?: stringResource(R.string.browse_unknown_file)
                        ListItem(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = fileId != null) {
                                    fileId?.let { id ->
                                        selectedFileIds = if (id in selectedFileIds) {
                                            selectedFileIds - id
                                        } else {
                                            selectedFileIds + id
                                        }
                                    }
                                }
                                .testTag("book-detail-delete-file-${fileId ?: option.book.id}"),
                            headlineContent = {
                                Text(fileLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                Text(
                                    listOfNotNull(
                                        option.format?.uppercase(),
                                        option.sizeBytes?.let(::formatFileSize)
                                    ).joinToString(" · ")
                                )
                            },
                            leadingContent = {
                                Checkbox(
                                    checked = checked,
                                    enabled = fileId != null,
                                    onCheckedChange = { value ->
                                        if (fileId != null) {
                                            selectedFileIds = if (value) {
                                                selectedFileIds + fileId
                                            } else {
                                                selectedFileIds - fileId
                                            }
                                        }
                                    }
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selectedOptions.map { it.book }) },
                enabled = !loading && selectedOptions.isNotEmpty(),
                modifier = Modifier.testTag("book-detail-delete-file-picker-confirm")
            ) { Text(stringResource(R.string.browse_delete_local)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.common_cancel))
            }
        },
        modifier = Modifier.testTag("book-detail-delete-file-picker")
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookDetailAvailableFileDetails(
    group: AvailableFileGroup,
    onDownload: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    downloadingFileIds: Set<String>,
    queuedDownloadFileIds: Set<String>,
    isOffline: Boolean,
    onDismissRequest: () -> Unit
) {
    val progress = availableFileGroupDownloadProgress(group)
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                stringResource(
                    R.string.browse_file_group_title,
                    group.groupName,
                    group.options.size
                )
            )
        },
        text = {
            Column {
                Text(bookDetailGroupProgressLabel(progress))
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    itemsIndexed(group.options, key = { index, option ->
                        option.fileId ?: option.filename?.ifBlank { "file-$index" } ?: "file-$index"
                    }) { _, option ->
                        val fileLabel = option.filename
                            ?: option.fileId
                            ?: stringResource(R.string.browse_unknown_file)
                        val action = groupedFileAction(
                            option = option,
                            downloadingFileIds = downloadingFileIds,
                            queuedDownloadFileIds = queuedDownloadFileIds
                        )
                        ListItem(
                            headlineContent = {
                                Text(
                                    fileLabel,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            supportingContent = {
                                Text(
                                    listOfNotNull(
                                        stringResource(action.labelRes),
                                        option.sizeBytes?.let { size -> formatFileSize(size) }
                                    ).joinToString(" · ")
                                )
                            },
                            trailingContent = {
                                when (action) {
                                    GroupedFileAction.DOWNLOAD -> OutlinedButton(
                                        onClick = { onDownload(singleFileDownloadBook(option)) },
                                        enabled = !isOffline
                                    ) { Text(stringResource(R.string.browse_download)) }
                                    GroupedFileAction.DOWNLOADING -> Text(
                                        stringResource(R.string.browse_downloading),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    GroupedFileAction.DELETE -> OutlinedButton(
                                        onClick = { onDeleteLocalCopy(singleFileDownloadBook(option)) },
                                        enabled = !isOffline
                                    ) { Text(stringResource(R.string.browse_delete)) }
                                }
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(R.string.common_close)) }
        },
        modifier = Modifier.testTag("book-detail-available-file-details")
    )
}

@Composable
private fun BookDetailOtherVersions(
    versions: List<BookSummary>,
    libraryNamesById: Map<String, String>,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onBookSelected: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("book-detail-other-versions"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(stringResource(R.string.browse_other_versions), style = MaterialTheme.typography.titleLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(versions, key = { "other-version-${it.id}" }) { version ->
                val format = version.format
                    ?.trim()
                    ?.trimStart('.')
                    ?.takeIf { it.isNotBlank() }
                    ?.uppercase()
                    ?: version.mediaKind.name
                        .lowercase()
                        .replaceFirstChar { it.titlecase() }
                        .takeUnless { version.mediaKind == MediaKind.UNKNOWN }
                val supportingText = listOfNotNull(
                    format,
                    libraryNamesById[version.libraryId]
                ).distinct().joinToString(" · ").takeIf { it.isNotBlank() }
                ShelfBookCard(
                    book = version,
                    supportingText = supportingText,
                    coverLoader = coverLoader,
                    onClick = { onBookSelected(version) },
                    onDeleteLocalCopy = { onDeleteLocalCopy(version) },
                    modifier = Modifier.testTag("book-detail-other-version-${version.id}")
                )
            }
        }
    }
}

private enum class SeriesNeighborDirection(
    @StringRes val labelRes: Int,
    @StringRes val emptyLabelRes: Int
) {
    PREVIOUS(R.string.browse_previous, R.string.browse_start_of_series),
    NEXT(R.string.browse_next, R.string.browse_end_of_series)
}

@Composable
private fun SeriesNeighborNavigation(
    seriesName: String,
    neighbors: SeriesBookNeighbors,
    onBookSelected: (BookSummary, Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("series-neighbor-navigation"),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        OrbitEyebrow(stringResource(R.string.browse_series_navigation))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SeriesNeighborButton(
                direction = SeriesNeighborDirection.PREVIOUS,
                book = neighbors.previous,
                seriesName = seriesName,
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                modifier = Modifier.weight(1f).testTag("series-previous-book"),
                onClick = onBookSelected
            )
            SeriesNeighborButton(
                direction = SeriesNeighborDirection.NEXT,
                book = neighbors.next,
                seriesName = seriesName,
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                modifier = Modifier.weight(1f).testTag("series-next-book"),
                onClick = onBookSelected
            )
        }
    }
}

@Composable
private fun SeriesNeighborButton(
    direction: SeriesNeighborDirection,
    book: BookSummary?,
    seriesName: String,
    icon: ImageVector,
    modifier: Modifier,
    onClick: (BookSummary, Boolean) -> Unit
) {
    val bookLabel = book?.let { neighbor ->
        listOfNotNull(
            neighbor.seriesIndex?.let(::formatSeriesIndex)?.let { "#$it" },
            neighbor.title
        ).joinToString(" \u00B7 ")
    }
    val directionLabel = stringResource(direction.labelRes)
    val emptyLabel = stringResource(direction.emptyLabelRes)
    val neighborDescription = if (bookLabel != null) {
        stringResource(
            R.string.browse_neighbor_book_cd,
            directionLabel,
            seriesName,
            bookLabel
        )
    } else {
        stringResource(R.string.browse_neighbor_none_cd, directionLabel, seriesName)
    }
    Card(
        onClick = { book?.let { onClick(it, direction == SeriesNeighborDirection.PREVIOUS) } },
        enabled = book != null,
        modifier = modifier
            .height(46.dp)
            .semantics {
                contentDescription = neighborDescription
            },
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (direction == SeriesNeighborDirection.PREVIOUS) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = if (direction == SeriesNeighborDirection.PREVIOUS) {
                    Alignment.Start
                } else {
                    Alignment.End
                }
            ) {
                Text(directionLabel, style = MaterialTheme.typography.labelLarge)
                Text(
                    text = bookLabel ?: emptyLabel,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (direction == SeriesNeighborDirection.NEXT) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun BookDetailReadingStatusMenu(
    expanded: Boolean,
    currentStatus: BookReadStatus?,
    options: List<BookReadStatus> = BOOK_READ_STATUS_OPTIONS,
    onDismissRequest: () -> Unit,
    onStatusSelected: (BookReadStatus) -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.testTag("book-detail-status-menu")
    ) {
        options.forEach { status ->
            DropdownMenuItem(
                text = { Text(stringResource(status.displayLabelRes())) },
                leadingIcon = {
                    RadioButton(
                        selected = status == currentStatus,
                        onClick = null
                    )
                },
                modifier = Modifier.testTag("book-detail-status-${status.wireValue}"),
                onClick = { onStatusSelected(status) }
            )
        }
    }
}

internal fun bookDetailReadingStatusActionLabel(): String = "Mark as..."

@Composable
private fun BookDetailDownloadProgress(
    displayBook: BookSummary,
    downloadProgress: Float?,
    selectedGroupIsMultipart: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("book-download-status"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val transferVerb = if (displayBook.isDownloaded && !selectedGroupIsMultipart) {
            stringResource(R.string.browse_updating_local)
        } else {
            stringResource(R.string.browse_downloading)
        }
        Text(
            downloadProgress?.let { progressValue ->
                stringResource(
                    R.string.browse_progress_percent,
                    transferVerb,
                    (progressValue * 100).toInt()
                )
            } ?: stringResource(R.string.browse_progress_ellipsis, transferVerb),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (downloadProgress != null) {
            LinearProgressIndicator(
                progress = { downloadProgress },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Text(
            stringResource(R.string.browse_cancel_hint),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

internal fun showBookDetailSessionHistoryButton(book: BookSummary): Boolean =
    book.mediaKind in setOf(MediaKind.AUDIO, MediaKind.EPUB, MediaKind.PDF, MediaKind.COMIC) &&
        (book.readStatus == BookReadStatus.READING || book.readStatus == BookReadStatus.REREADING)

internal fun bookDetailPrimaryActionLabel(book: BookSummary): String =
    if (book.mediaKind == MediaKind.AUDIO) "Play" else "Read"

@StringRes
internal fun bookDetailPrimaryActionLabelRes(book: BookSummary): Int =
    if (book.mediaKind == MediaKind.AUDIO) R.string.browse_play else R.string.browse_read

internal fun bookDetailReadingProgressLabel(book: BookSummary): String? {
    val progress = normalizeStoredProgressPercent(book.progressPercent?.takeIf { it.isFinite() })
    val completed = book.isRead || progress?.let { it >= 99.5f } == true
    val currentlyReading = !completed && book.hasReadingActivity() && book.isStillInProgress()
    if (!completed && !currentlyReading) return null

    val status = if (completed) "Read" else "Reading"
    val percentage = progress?.let(::formatBookDetailProgressPercent) ?: return status
    return "$status \u00B7 $percentage%"
}

@StringRes
internal fun bookDetailReadingProgressStatusRes(book: BookSummary): Int? {
    val progress = normalizeStoredProgressPercent(book.progressPercent?.takeIf { it.isFinite() })
    val completed = book.isRead || progress?.let { it >= 99.5f } == true
    val currentlyReading = !completed && book.hasReadingActivity() && book.isStillInProgress()
    if (!completed && !currentlyReading) return null
    return if (completed) R.string.browse_read else R.string.browse_reading
}

internal fun bookDetailProgressPercentText(book: BookSummary): String? {
    val progress = normalizeStoredProgressPercent(
        (book.progressSourcePercent ?: book.progressPercent)?.takeIf { it.isFinite() }
    )
    return progress?.let(::formatBookDetailProgressPercent)
}

internal fun bookDetailCoverProgressPercent(
    selectedBook: BookSummary,
    progressSourceBook: BookSummary?
): Float? = normalizeStoredProgressPercent(
    selectedBook.progressSourcePercent?.takeIf { it.isFinite() }
        ?: progressSourceBook?.progressPercent?.takeIf { it.isFinite() }
        ?: selectedBook.progressPercent?.takeIf { it.isFinite() }
)

internal fun bookDetailCoverProgressPercent(
    currentBook: BookSummary,
    selectedBook: BookSummary,
    progressSourceBook: BookSummary?
): Float? = normalizeStoredProgressPercent(
    currentBook.progressSourcePercent?.takeIf { it.isFinite() }
        ?: currentBook.progressPercent?.takeIf { it.isFinite() }
        ?: progressSourceBook?.progressSourcePercent?.takeIf { it.isFinite() }
        ?: progressSourceBook?.progressPercent?.takeIf { it.isFinite() }
        ?: selectedBook.progressPercent?.takeIf { it.isFinite() }
)

internal fun bookDetailProgressSourceBook(
    currentBook: BookSummary,
    availableFiles: List<BookFileOption>
): BookSummary? {
    currentBook.progressSourceFileId?.let { sourceFileId ->
        return availableFiles.firstOrNull { it.fileId == sourceFileId }?.book
            ?: currentBook.takeIf { it.fileId == sourceFileId }
    }
    val candidates = (listOf(currentBook) + availableFiles.map(BookFileOption::book))
        .filter { it.progressPercent?.isFinite() == true }
    val distinctFileIds = candidates.mapNotNull(BookSummary::fileId).distinct()
    return when {
        distinctFileIds.size > 1 -> null
        distinctFileIds.size == 1 -> candidates.firstOrNull { it.fileId == distinctFileIds.single() }
        else -> candidates.singleOrNull()
    }
}

internal fun bookDetailProgressFormatLabel(book: BookSummary): String =
    book.progressSourceFormat?.takeIf { it.isNotBlank() }
        ?: if (book.progressSourceFileId != null && book.progressSourceFileId != book.fileId) {
            ""
        } else if (
            book.progressSourceFileId == null && book.availableFormats.distinct().size > 1
        ) {
            ""
        } else if (book.mediaKind == MediaKind.AUDIO) {
            "Audiobook"
        } else {
            book.format?.uppercase() ?: ""
        }

private fun formatBookDetailProgressPercent(progress: Float): String =
    String.format(java.util.Locale.US, "%.2f", progress.coerceIn(0f, 100f))
        .trimEnd('0')
        .trimEnd('.')

internal enum class BookDetailInlineTransfer(
    val contentDescription: String,
    @StringRes val descriptionRes: Int
) {
    DOWNLOAD("Download", R.string.browse_download),
    DOWNLOAD_REMAINING("Download remaining", R.string.browse_download_remaining),
    RETRY_DOWNLOAD("Retry download", R.string.browse_retry_download),
    CANCEL_DOWNLOAD("Cancel download", R.string.browse_cancel_download)
}

internal data class BookDetailActionState(
    val inlineTransfer: BookDetailInlineTransfer?,
    val overflowTransferLabel: String?,
    val showDeleteLocal: Boolean,
    @StringRes val overflowTransferRes: Int? = null,
    val overflowTransferIsCancel: Boolean = false
) {
    val showDeleteLocalDirectly: Boolean
        get() = showDeleteLocal && overflowTransferLabel == null
    val hasFixedOverflow: Boolean
        get() = overflowTransferLabel != null || showDeleteLocal
}

internal fun bookDetailActionState(
    isDownloaded: Boolean,
    isDownloading: Boolean,
    downloadFailed: Boolean,
    isPartial: Boolean = false,
    permissionDenied: Boolean = false,
    hasDownloadUpdate: Boolean,
    isOfflineSnapshot: Boolean,
    isServerMissing: Boolean = false
): BookDetailActionState = if (isServerMissing) {
    BookDetailActionState(
        inlineTransfer = if (isDownloading) BookDetailInlineTransfer.CANCEL_DOWNLOAD else null,
        overflowTransferLabel = null,
        showDeleteLocal = isDownloaded
    )
} else if (!isDownloaded) {
    BookDetailActionState(
        inlineTransfer = when {
            isDownloading -> BookDetailInlineTransfer.CANCEL_DOWNLOAD
            permissionDenied -> null
            downloadFailed -> BookDetailInlineTransfer.RETRY_DOWNLOAD
            isPartial -> BookDetailInlineTransfer.DOWNLOAD_REMAINING
            else -> BookDetailInlineTransfer.DOWNLOAD
        },
        overflowTransferLabel = null,
        showDeleteLocal = false
    )
} else {
    BookDetailActionState(
        inlineTransfer = null,
        overflowTransferLabel = when {
            isDownloading -> "Cancel update"
            (hasDownloadUpdate || downloadFailed) && !isOfflineSnapshot -> "Update local"
            else -> null
        },
        showDeleteLocal = true,
        overflowTransferRes = when {
            isDownloading -> R.string.browse_cancel_update
            (hasDownloadUpdate || downloadFailed) && !isOfflineSnapshot ->
                R.string.browse_update_local
            else -> null
        },
        overflowTransferIsCancel = isDownloading
    )
}

internal data class BookDetailActionRowLayout(
    val showInlineStatusAction: Boolean,
    val showInlineTransferAction: Boolean,
    val showMore: Boolean,
    val moreSlotWidth: Float
)

internal fun bookDetailActionRowLayout(
    availableWidth: Float,
    readWidth: Float,
    previewWidth: Float,
    markWidth: Float,
    hasInlineTransfer: Boolean,
    hasFixedOverflow: Boolean,
    hasSessionHistory: Boolean = false,
    sessionHistoryWidth: Float = 32f,
    iconWidth: Float = 40f,
    spacing: Float = 2f
): BookDetailActionRowLayout {
    val baseRequiredWidths = buildList {
        if (hasSessionHistory) add(sessionHistoryWidth)
        add(readWidth)
        add(previewWidth)
    }
    fun occupied(widths: List<Float>): Float =
        widths.sum() + spacing * (widths.size - 1).coerceAtLeast(0)

    val withInlineStatus = buildList {
        addAll(baseRequiredWidths)
        if (hasInlineTransfer) add(iconWidth)
        add(markWidth)
        if (hasFixedOverflow) add(iconWidth)
    }
    val showInlineStatus = occupied(withInlineStatus) <= availableWidth
    val showMoreAfterStatus = hasFixedOverflow || !showInlineStatus
    val withInlineTransfer = buildList {
        addAll(baseRequiredWidths)
        if (hasInlineTransfer) add(iconWidth)
        if (showMoreAfterStatus) add(iconWidth)
    }
    val showInlineTransfer = !hasInlineTransfer || occupied(withInlineTransfer) <= availableWidth
    val showMore = showMoreAfterStatus || (hasInlineTransfer && !showInlineTransfer)
    return BookDetailActionRowLayout(
        showInlineStatusAction = showInlineStatus,
        showInlineTransferAction = showInlineTransfer,
        showMore = showMore,
        moreSlotWidth = if (showMore) iconWidth else 0f
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookDetailProviderLinks(providerIds: List<BookProviderId>) {
    val links = providerIds.mapNotNull { providerId ->
        providerUrl(providerId)?.let { url -> providerId to url }
    }
    if (links.isEmpty()) return
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(stringResource(R.string.browse_metadata_sources), style = MaterialTheme.typography.titleMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            links.forEach { (providerId, url) ->
                val name = providerDisplayName(providerId.provider)
                val providerPageDescription = stringResource(
                    R.string.browse_open_provider_page,
                    name
                )
                Card(
                    modifier = Modifier
                        .clickable {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            runCatching { context.startActivity(intent) }
                        }
                        .semantics { contentDescription = providerPageDescription },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    shape = MaterialTheme.shapes.extraSmall
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(text = name, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailLabelGroup(
    title: String,
    labels: List<String>,
    onLabelClick: ((String) -> Unit)? = null,
    collapsible: Boolean = false,
    initiallyCollapsed: Boolean = false
) {
    val distinctLabels = labels.filter { it.isNotBlank() }.distinct()
    if (distinctLabels.isEmpty()) return
    var expanded by remember(title) { mutableStateOf(!initiallyCollapsed) }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = if (collapsible) Modifier.weight(1f) else Modifier
            )
            if (collapsible) {
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(
                            if (expanded) R.string.browse_collapse_title else R.string.browse_expand_title_arg,
                            title
                        )
                    )
                }
            }
        }
        if (!collapsible || expanded) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                distinctLabels.forEach { label ->
                    val filterDescription = stringResource(R.string.browse_filter_by, title, label)
                    Card(
                        modifier = if (onLabelClick != null) {
                            Modifier
                                .clickable { onLabelClick(label) }
                                .semantics { contentDescription = filterDescription }
                        } else {
                            Modifier
                        },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        ),
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = label,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandableBookTitle(title: String) {
    var expanded by remember(title) { mutableStateOf(false) }
    var overflow by remember(title) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = if (expanded) Int.MAX_VALUE else 5,
            overflow = if (expanded) TextOverflow.Clip else TextOverflow.Ellipsis,
            onTextLayout = { overflow = it.hasVisualOverflow }
        )
        if (overflow || expanded) {
            TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
                Text(
                    if (expanded) {
                        stringResource(R.string.browse_collapse)
                    } else {
                        stringResource(R.string.browse_expand_title)
                    }
                )
            }
        }
    }
}

@Composable
private fun DetailMetadataGroup(title: String, entries: List<Pair<String, String>>) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            OrbitEyebrow(title)
            entries.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.width(78.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = value,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

/**
 * Vertical distance (in px) to shift the cover so its center lands on the physical
 * display's center, correcting for a Dialog root that is offset from the screen
 * (e.g. when the host Activity fits system windows but the dialog does not).
 */
internal fun coverCenterCorrectionPx(
    rootScreenY: Float,
    rootHeightPx: Float,
    physicalScreenHeightPx: Float
): Float {
    val physicalScreenCenterY = physicalScreenHeightPx / 2f
    val rootCenterY = rootScreenY + rootHeightPx / 2f
    return physicalScreenCenterY - rootCenterY
}

internal fun isPointInsideTransformedCover(
    pointX: Float,
    pointY: Float,
    coverLeft: Float,
    coverTop: Float,
    coverWidth: Float,
    coverHeight: Float,
    scale: Float,
    panX: Float,
    panY: Float
): Boolean {
    if (coverWidth <= 0f || coverHeight <= 0f || scale <= 0f) return false
    val centerX = coverLeft + coverWidth / 2f + panX
    val centerY = coverTop + coverHeight / 2f + panY
    val halfWidth = coverWidth * scale / 2f
    val halfHeight = coverHeight * scale / 2f
    return pointX in (centerX - halfWidth)..(centerX + halfWidth) &&
        pointY in (centerY - halfHeight)..(centerY + halfHeight)
}

private fun physicalDisplayHeightPx(context: Context): Int {
    val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        windowManager.maximumWindowMetrics.bounds.height()
    } else {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        metrics.heightPixels
    }
}

internal fun bookCoverViewerOptions(
    currentBook: BookSummary,
    candidates: List<BookSummary>
): List<BookSummary> {
    return (listOf(currentBook) + candidates)
        .filter { book ->
            val coverUrl = if (book.mediaKind == MediaKind.AUDIO) {
                book.audiobookCoverUrl ?: book.coverUrl
            } else {
                book.coverUrl ?: book.audiobookCoverUrl
            }
            !coverUrl.isNullOrBlank()
        }
        .distinctBy { book ->
            val coverUrl = if (book.mediaKind == MediaKind.AUDIO) {
                book.audiobookCoverUrl ?: book.coverUrl
            } else {
                book.coverUrl ?: book.audiobookCoverUrl
            }
            // The API can omit the medium-specific URL and return the generic cover URL
            // for both files. Keep book and audiobook entries selectable because the
            // cover loader still resolves their medium-specific fallback independently.
            if (coverUrl.isNullOrBlank()) {
                "${book.id}:${book.fileId}:${book.mediaKind}"
            } else {
                "$coverUrl:${book.mediaKind}"
            }
        }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FullScreenCoverViewer(
    book: BookSummary,
    coverOptions: List<BookSummary> = listOf(book),
    coverLoader: suspend (BookSummary) -> ByteArray?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val resolvedCoverOptions = remember(book, coverOptions) { bookCoverViewerOptions(book, coverOptions) }
    var selectedBook by remember(book.id, book.fileId) { mutableStateOf(book) }
    LaunchedEffect(book.id, book.fileId, resolvedCoverOptions) {
        if (resolvedCoverOptions.none { it.id == selectedBook.id && it.fileId == selectedBook.fileId }) {
            selectedBook = resolvedCoverOptions.firstOrNull() ?: book
        }
    }
    var coverBytes by remember(
        selectedBook.id,
        selectedBook.fileId,
        selectedBook.coverUrl,
        selectedBook.audiobookCoverUrl,
        selectedBook.updatedAtMillis
    ) { mutableStateOf<ByteArray?>(null) }
    var pendingDownloadBytes by remember { mutableStateOf<ByteArray?>(null) }
    fun showExportResult(result: CoverExportResult) {
        Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
    }
    fun export(bytes: ByteArray) {
        showExportResult(exportCoverImage(context, selectedBook.title, bytes))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val bytes = pendingDownloadBytes
        pendingDownloadBytes = null
        if (granted && bytes != null) {
            export(bytes)
        } else if (!granted) {
            showExportResult(
                CoverExportResult(
                    false,
                    context.getString(R.string.browse_cover_export_permission)
                )
            )
        }
    }
    fun requestExport() {
        val bytes = coverBytes
        if (bytes == null) {
            showExportResult(
                CoverExportResult(
                    false,
                    context.getString(R.string.browse_cover_export_unavailable)
                )
            )
        } else if (
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloadBytes = bytes
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            export(bytes)
        }
    }
    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        selectedBook.id,
        selectedBook.fileId,
        selectedBook.coverUrl,
        selectedBook.audiobookCoverUrl,
        selectedBook.updatedAtMillis
    ) {
        val bytes = try {
            coverLoader(selectedBook)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            null
        }
        coverBytes = bytes
        value = if (bytes != null && bytes.isNotEmpty()) {
            try {
                withContext(Dispatchers.Default) {
                    decodeCoverBitmap(bytes, targetWidth = 1080, targetHeight = 1620)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }
    val density = LocalDensity.current
    var scale by remember(book.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(book.id) { mutableStateOf(Offset.Zero) }
    var coverLayoutPosition by remember(book.id) { mutableStateOf(Offset.Zero) }
    var coverLayoutSize by remember(book.id) { mutableStateOf(IntSize.Zero) }
    var menuAnchor by remember(book.id) { mutableStateOf<Offset?>(null) }
    val minScale = 1f
    val maxScale = 4f
    val presetZoomScale = 2.5f
    val fullscreenCoverDescription = stringResource(
        R.string.browse_fullscreen_cover_description,
        selectedBook.title
    )

    fun boundedPan(candidate: Offset, currentScale: Float): Offset {
        if (currentScale <= minScale || coverLayoutSize == IntSize.Zero) return Offset.Zero
        val maxX = (coverLayoutSize.width * (currentScale - 1f)) / 2f
        val maxY = (coverLayoutSize.height * (currentScale - 1f)) / 2f
        return Offset(candidate.x.coerceIn(-maxX, maxX), candidate.y.coerceIn(-maxY, maxY))
    }

    fun resetTransform() {
        scale = minScale
        panOffset = Offset.Zero
    }

    fun isInsideVisibleCover(position: Offset): Boolean = isPointInsideTransformedCover(
        pointX = position.x,
        pointY = position.y,
        coverLeft = coverLayoutPosition.x,
        coverTop = coverLayoutPosition.y,
        coverWidth = coverLayoutSize.width.toFloat(),
        coverHeight = coverLayoutSize.height.toFloat(),
        scale = scale,
        panX = panOffset.x,
        panY = panOffset.y
    )

    val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(minScale, maxScale)
        scale = newScale
        panOffset = boundedPan(panOffset + panChange, newScale)
    }

    var verticalCorrectionPx by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogView = androidx.compose.ui.platform.LocalView.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .onGloballyPositioned { coordinates ->
                    val dialogLocation = IntArray(2)
                    dialogView.getLocationOnScreen(dialogLocation)
                    val rootScreenY = dialogLocation[1] + coordinates.positionInWindow().y
                    val rootHeightPx = coordinates.size.height.toFloat()
                    val physicalHeightPx = physicalDisplayHeightPx(context).toFloat()
                    verticalCorrectionPx = coverCenterCorrectionPx(
                        rootScreenY = rootScreenY,
                        rootHeightPx = rootHeightPx,
                        physicalScreenHeightPx = physicalHeightPx
                    )
                }
                .pointerInput(book.id) {
                    detectTapGestures(
                        onTap = { position ->
                            if (isInsideVisibleCover(position)) {
                                resetTransform()
                            } else {
                                onDismiss()
                            }
                        },
                        onDoubleTap = { position ->
                            if (isInsideVisibleCover(position)) {
                                if (scale > minScale) {
                                    resetTransform()
                                } else {
                                    scale = presetZoomScale
                                    panOffset = Offset.Zero
                                }
                            } else {
                                onDismiss()
                            }
                        },
                        onLongPress = { position ->
                            if (isInsideVisibleCover(position)) menuAnchor = position
                        }
                    )
                }
                .transformable(state = transformableState)
                .semantics {
                    contentDescription = fullscreenCoverDescription
                },
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(0, verticalCorrectionPx.roundToInt()) }
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                val ratio = bitmap?.let { loadedBitmap ->
                    intrinsicCoverAspectRatio(loadedBitmap.width, loadedBitmap.height)
                } ?: selectedBook.coverAspectRatio.widthToHeight.coerceAtLeast(0.01f)
                val hasCoverChoices = resolvedCoverOptions.size > 1
                val coverChoiceSpace = if (hasCoverChoices) 108.dp else 0.dp
                val availableCoverHeight = (maxHeight - coverChoiceSpace).coerceAtLeast(1.dp)
                val coverWidth = minOf(maxWidth, availableCoverHeight * ratio)
                val coverHeight = minOf(availableCoverHeight, maxWidth / ratio)
                val coverViewerMaxWidth = maxWidth
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(coverWidth)
                            .height(coverHeight)
                            .testTag("book-cover-viewer-main-cover")
                            .onGloballyPositioned { coverLayoutPosition = it.positionInRoot() }
                            .onSizeChanged { coverLayoutSize = it }
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = panOffset.x,
                                translationY = panOffset.y
                            )
                            .then(
                                if (bitmap == null) {
                                    Modifier.background(
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primaryContainer,
                                                MaterialTheme.colorScheme.tertiaryContainer
                                            )
                                        )
                                    )
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap!!.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Text(
                                text = selectedBook.title.take(1).uppercase(),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.displaySmall
                            )
                        }
                    }
                    if (hasCoverChoices) {
                        LazyRow(
                            modifier = Modifier
                                .testTag("book-cover-viewer-options")
                                .widthIn(max = coverViewerMaxWidth),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Bottom,
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            itemsIndexed(
                                items = resolvedCoverOptions,
                                key = { _, option -> "${option.id}:${option.fileId}:${option.coverUrl}:${option.audiobookCoverUrl}" }
                            ) { index, option ->
                                val selected = option.id == selectedBook.id && option.fileId == selectedBook.fileId
                                val label = stringResource(
                                    if (option.mediaKind == MediaKind.AUDIO) {
                                        R.string.browse_cover_option_audiobook
                                    } else {
                                        R.string.browse_cover_option_book
                                    }
                                )
                                val optionDescription = stringResource(
                                    R.string.browse_cover_option_description,
                                    label,
                                    option.title
                                )
                                val selectedDescription = stringResource(
                                    R.string.browse_cover_option_selected
                                )
                                Box(
                                    modifier = Modifier
                                        .width(64.dp)
                                        .wrapContentHeight()
                                        .clip(MaterialTheme.shapes.small)
                                        .then(
                                            if (selected) {
                                                Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable {
                                            selectedBook = option
                                            resetTransform()
                                        }
                                        .semantics {
                                            contentDescription = optionDescription
                                            stateDescription = if (selected) {
                                                selectedDescription
                                            } else {
                                                ""
                                            }
                                        }
                                        .testTag("book-cover-viewer-option-$index"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BookCover(
                                        option,
                                        coverLoader,
                                        targetSize = IntSize(128, 168),
                                        useIntrinsicThumbnailAspectRatio = true
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val anchor = menuAnchor
            if (anchor != null) {
                val anchorOffset = with(density) { DpOffset(anchor.x.toDp(), anchor.y.toDp()) }
                DropdownMenu(
                    expanded = true,
                    onDismissRequest = { menuAnchor = null },
                    offset = anchorOffset
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.browse_download)) },
                        onClick = {
                            menuAnchor = null
                            requestExport()
                        }
                    )
                }
            }
        }
    }
}

private const val UNKNOWN_FORMAT_TITLE = "Unknown format"

internal data class SeriesBookSection(
    val key: String,
    val title: String?,
    val books: List<BookSummary>
)

@Composable
internal fun SeriesBookSectionHeader(
    sectionKey: String,
    label: String,
    collapsible: Boolean,
    collapsed: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .testTag("series-section-$sectionKey"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        HorizontalDivider(
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f)
                .testTag("series-section-divider-$sectionKey")
        )
        if (collapsible) {
            IconButton(
                onClick = onToggle,
                modifier = Modifier.testTag("series-section-toggle-$sectionKey")
            ) {
                Icon(
                    imageVector = if (collapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                    contentDescription = stringResource(
                        if (collapsed) R.string.browse_expand_title_arg else R.string.browse_collapse_title,
                        label
                    )
                )
            }
        }
    }
}

internal data class SeriesReadAction(val label: Int, val book: BookSummary)

internal fun seriesReadAction(books: List<BookSummary>): SeriesReadAction? {
    val ordered = books.sortedWith(
        compareBy<BookSummary> { it.seriesIndex ?: Double.MAX_VALUE }
            .thenBy { it.title.lowercase() }
            .thenBy { it.id }
    )
    val inProgress = ordered.filter { book ->
        !book.isRead && book.progressPercent?.let { it >= 99.5f } != true &&
            (book.readStatus == BookReadStatus.READING || book.readStatus == BookReadStatus.REREADING ||
                (book.progressPercent ?: 0f) > 0f ||
                (book.progressPositionMs ?: 0L) > 0L ||
                (book.progressPageIndex ?: 0) > 0 ||
                !book.progressLabel.isNullOrBlank() || book.lastReadAtMillis != null)
    }.sortedWith(
        compareByDescending<BookSummary> { it.lastReadAtMillis ?: 0L }
            .thenBy { it.seriesIndex ?: Double.MAX_VALUE }
            .thenBy { it.id }
    ).firstOrNull()
    if (inProgress != null) return SeriesReadAction(
        if (inProgress.mediaKind == MediaKind.AUDIO) R.string.browse_resume_listening
        else R.string.browse_resume_reading,
        inProgress
    )

    val completed = ordered.filter {
        it.isRead || it.readStatus == BookReadStatus.READ || it.readStatus == BookReadStatus.SKIMMED
    }
    if (completed.isNotEmpty()) {
        val lastCompletedIndex = completed.maxOf { it.seriesIndex ?: Double.MIN_VALUE }
        ordered.firstOrNull { (it.seriesIndex ?: Double.MAX_VALUE) > lastCompletedIndex }?.let {
            return SeriesReadAction(R.string.browse_continue_reading, it)
        }
        return null
    }
    return ordered.firstOrNull()?.let { SeriesReadAction(R.string.browse_start_reading, it) }
}

internal fun toggledSeriesGroupingMode(
    current: SeriesGroupingMode,
    requested: SeriesGroupingMode
): SeriesGroupingMode = if (current == requested) SeriesGroupingMode.NONE else requested

internal fun toggledSeriesSectionKeys(
    collapsedKeys: Set<String>,
    sectionKey: String
): Set<String> = if (sectionKey in collapsedKeys) collapsedKeys - sectionKey else collapsedKeys + sectionKey

internal fun seriesBookSections(
    books: List<BookSummary>,
    libraries: List<LibrarySummary>,
    groupingMode: SeriesGroupingMode
): List<SeriesBookSection> {
    val orderedBooks = books.sortedWith(
        compareBy<BookSummary> { it.seriesIndex ?: Double.MAX_VALUE }
            .thenBy { it.title.lowercase() }
            .thenBy { it.id }
    )
    if (groupingMode == SeriesGroupingMode.NONE) {
        return listOf(SeriesBookSection(key = "all", title = null, books = orderedBooks))
    }

    val libraryNames = libraries.associate { it.id to it.name }
    val libraryOrder = libraries.mapIndexed { index, library -> library.id to index }.toMap()
    val keyedBooks = orderedBooks.map { book ->
        when (groupingMode) {
            SeriesGroupingMode.LIBRARY -> {
                val title = libraryNames[book.libraryId] ?: book.libraryId
                Triple(book.libraryId, title, book)
            }
            SeriesGroupingMode.FORMAT -> {
                val title = book.format
                    ?.trim()
                    ?.trimStart('.')
                    ?.takeIf { it.isNotBlank() }
                    ?.uppercase()
                    ?: book.mediaKind.name
                        .takeUnless { book.mediaKind == MediaKind.UNKNOWN }
                        ?: UNKNOWN_FORMAT_TITLE
                Triple(title.lowercase(), title, book)
            }
            SeriesGroupingMode.NONE -> error("Handled above")
        }
    }
    return keyedBooks
        .groupBy { it.first }
        .map { (key, entries) ->
            SeriesBookSection(
                key = key,
                title = entries.first().second,
                books = entries.map { it.third }
            )
        }
        .sortedWith(
            when (groupingMode) {
                SeriesGroupingMode.LIBRARY -> compareBy<SeriesBookSection>(
                    { libraryOrder[it.key] ?: Int.MAX_VALUE },
                    { it.title?.lowercase().orEmpty() }
                )
                SeriesGroupingMode.FORMAT -> compareBy { it.title?.lowercase().orEmpty() }
                SeriesGroupingMode.NONE -> compareBy { 0 }
            }
        )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeriesGroupingControls(
    groupingMode: SeriesGroupingMode,
    onGroupingModeChange: (SeriesGroupingMode) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().testTag("series-grouping-controls"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(stringResource(R.string.browse_separate_by), style = MaterialTheme.typography.titleMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = groupingMode == SeriesGroupingMode.LIBRARY,
                onClick = {
                    onGroupingModeChange(
                        toggledSeriesGroupingMode(groupingMode, SeriesGroupingMode.LIBRARY)
                    )
                },
                label = { Text(stringResource(R.string.browse_library)) },
                modifier = Modifier.testTag("series-group-by-library")
            )
            FilterChip(
                selected = groupingMode == SeriesGroupingMode.FORMAT,
                onClick = {
                    onGroupingModeChange(
                        toggledSeriesGroupingMode(groupingMode, SeriesGroupingMode.FORMAT)
                    )
                },
                label = { Text(stringResource(R.string.browse_file_format)) },
                modifier = Modifier.testTag("series-group-by-format")
            )
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
private fun SeriesDetails(
    seriesKey: String,
    seriesNameHint: String? = null,
    onSeriesNameResolved: (String) -> Unit = {},
    books: List<BookSummary>,
    libraries: List<LibrarySummary>,
    groupingMode: SeriesGroupingMode,
    onGroupingModeChange: (SeriesGroupingMode) -> Unit,
    modifier: Modifier,
    coverLoader: suspend (BookSummary) -> ByteArray?,
    detailLoader: suspend (String) -> SeriesDetailInfo?,
    bookDetailLoader: suspend (BookSummary) -> BookDetailInfo?,
    onBookSelected: (BookSummary) -> Unit,
    onDeleteLocalCopy: (BookSummary) -> Unit,
    onDeleteLocalCopies: (List<BookSummary>) -> Unit,
    downloadState: BrowserState? = null,
    onDownload: ((BookSummary) -> Unit)? = null,
    onBulkDownload: ((String, List<BookSummary>) -> Unit)? = null,
    onCancelDownload: ((BookSummary) -> Unit)? = null,
    onClearFailedDownload: ((BookSummary) -> Unit)? = null,
    onMarkAsRead: (BookSummary) -> Unit,
    onMarkAsUnread: (BookSummary) -> Unit,
    onMarkAsStatus: ((BookSummary, BookReadStatus) -> Unit)? = null,
    onGenreSelected: (String) -> Unit
) {
    val seriesDownloadScopeLabel = stringResource(R.string.browse_this_series)
    val localBooks = books
        .filter { (it.seriesId ?: it.seriesName) == seriesKey }
        .sortedWith(compareBy<BookSummary> { it.seriesIndex ?: Double.MAX_VALUE }.thenBy { it.title })
    val seriesDisplayName = localBooks.firstOrNull()?.seriesName
        ?.takeUnless { it == seriesKey }
        ?: seriesNameHint?.takeUnless { it == seriesKey }
        ?: stringResource(R.string.browse_series)
    val localDetail = SeriesDetailInfo(
        id = seriesKey,
        name = seriesDisplayName,
        bookCount = localBooks.size,
        readCount = localBooks.count { it.isRead },
        authors = localBooks.mapNotNull { it.author }.distinct(),
        books = localBooks
    )
    var isRefreshing by remember(seriesKey) { mutableStateOf(false) }
    var reloadKey by remember(seriesKey) { mutableIntStateOf(0) }
    val detail by produceState(initialValue = localDetail, seriesKey, reloadKey) {
        try {
            value = detailLoader(seriesKey) ?: value
        } finally {
            isRefreshing = false
        }
    }
    val displayedDetail = detail.copy(
        name = detail.name.takeUnless { it.isBlank() || it == seriesKey || it == "Series" } ?: seriesDisplayName,
        books = detail.books.map { book ->
            if (book.seriesName.isNullOrBlank() || book.seriesName == seriesKey || book.seriesName == "Series") {
                book.copy(seriesName = seriesDisplayName)
            } else {
                book
            }
        }
    )
    var selectedBookIds by remember(seriesKey) { mutableStateOf<Set<String>>(emptySet()) }
    val selectedBooks = remember(displayedDetail.books, selectedBookIds) {
        displayedDetail.books.filter { it.id in selectedBookIds }
    }
    LaunchedEffect(displayedDetail.books, selectedBookIds.isEmpty()) {
        if (selectedBookIds.isNotEmpty()) {
            selectedBookIds = selectedBookIds.intersect(displayedDetail.books.mapTo(mutableSetOf()) { it.id })
        }
    }
    val genericSeriesName = stringResource(R.string.browse_series)
    val resolvedSeriesName = displayedDetail.name.takeUnless {
        it.isBlank() || it == seriesKey || it == genericSeriesName
    }
    LaunchedEffect(seriesKey, resolvedSeriesName) {
        if (resolvedSeriesName != null && resolvedSeriesName != seriesNameHint) {
            onSeriesNameResolved(resolvedSeriesName)
        }
    }
    val onRefresh: () -> Unit = {
        if (!isRefreshing) {
            isRefreshing = true
            reloadKey += 1
        }
    }
    val bookSections = seriesBookSections(displayedDetail.books, libraries, groupingMode)
    var collapsedBookSectionKeys by remember(seriesKey, groupingMode) {
        mutableStateOf(emptySet<String>())
    }
    val readAction = seriesReadAction(displayedDetail.books)
    val completion = if (displayedDetail.bookCount > 0) displayedDetail.readCount.toFloat() / displayedDetail.bookCount else 0f
    val seriesDownloadCandidates = seriesSelectableFiles(
        booksWithLocalFilePathOverrides(
            books = displayedDetail.books,
            localFilePathOverrides = downloadState?.localFilePathOverrides.orEmpty()
        )
    )
    var showSeriesFileSelection by remember(seriesKey) { mutableStateOf(false) }
    var seriesFileSelectionCandidates by remember(seriesKey) {
        mutableStateOf<List<BookSummary>?>(null)
    }
    val activeSeriesFileSelectionCandidates = seriesFileSelectionCandidates ?: seriesDownloadCandidates
    var seriesSelectedFileIds by remember(seriesKey) { mutableStateOf<Set<String>>(emptySet()) }
    var seriesFrozenSelection by remember(seriesKey) { mutableStateOf<List<BookSummary>>(emptyList()) }
    var showSeriesDownloadConfirm by remember(seriesKey) { mutableStateOf(false) }
    var pendingSeriesLocalDeletes by remember(seriesKey) { mutableStateOf<List<BookSummary>?>(null) }
    var seriesFileSizes by remember(seriesKey) { mutableStateOf<Map<String, Long?>>(emptyMap()) }
    var seriesFileSizesLoading by remember(seriesKey) { mutableStateOf(false) }
    val seriesLocalCopies = localCopiesForBulkAction(
        books = seriesDownloadCandidates,
        localFilePathOverrides = downloadState?.localFilePathOverrides.orEmpty()
    )
    val seriesActiveFileIds = seriesDownloadCandidates
        .mapNotNull { it.fileId }
        .filterTo(linkedSetOf()) { it in downloadState?.downloadingFileIds.orEmpty() }
    val seriesFrozenFileIds = seriesFrozenSelection.mapNotNull { it.fileId }
    val seriesProgressFileIds = if (seriesFrozenFileIds.any { it in seriesActiveFileIds }) {
        seriesFrozenFileIds
    } else {
        seriesActiveFileIds.toList()
    }
    LaunchedEffect(showSeriesFileSelection, seriesDownloadCandidates) {
        if (!showSeriesFileSelection) return@LaunchedEffect
        val candidates = seriesDownloadCandidates.filter { it.fileId != null }
        seriesFileSizesLoading = candidates.isNotEmpty()
        seriesFileSizes = candidates.associate { book ->
            requireNotNull(book.fileId) to runCatching {
                bookDetailLoader(book)?.totalSizeBytes
            }.getOrNull()
        }
        seriesFileSizesLoading = false
    }
    if (showSeriesFileSelection) {
        SeriesFileSelectionDialog(
            candidates = activeSeriesFileSelectionCandidates,
            bookDetailLoader = bookDetailLoader,
            selectedFileIds = seriesSelectedFileIds,
            fileSizes = seriesFileSizes,
            fileSizesLoading = seriesFileSizesLoading,
            confirmLabel = R.string.browse_download_series,
            onSelectedFileIdsChange = { seriesSelectedFileIds = it },
            onDismissRequest = {
                showSeriesFileSelection = false
                seriesFileSelectionCandidates = null
            },
            onConfirm = { selection ->
                seriesFrozenSelection = selection
                showSeriesFileSelection = false
                seriesFileSelectionCandidates = null
                if (seriesFrozenSelection.isNotEmpty()) showSeriesDownloadConfirm = true
            }
        )
    }
    if (showSeriesDownloadConfirm) {
        AlertDialog(
            onDismissRequest = { showSeriesDownloadConfirm = false },
            title = { Text(stringResource(R.string.browse_download_series_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.browse_download_files_message,
                        seriesFrozenSelection.size
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSeriesDownloadConfirm = false
                        onBulkDownload?.invoke(seriesDownloadScopeLabel, seriesFrozenSelection)
                    },
                    modifier = Modifier.testTag("confirm-download-series")
                ) { Text(stringResource(R.string.common_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { showSeriesDownloadConfirm = false }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
    pendingSeriesLocalDeletes?.let { booksToDelete ->
        AlertDialog(
            onDismissRequest = { pendingSeriesLocalDeletes = null },
            title = {
                Text(
                    if (booksToDelete.size == 1) {
                        stringResource(R.string.browse_delete_local_copy_title)
                    } else {
                        stringResource(
                            R.string.browse_delete_local_copies_title,
                            booksToDelete.size
                        )
                    }
                )
            },
            text = {
                Text(stringResource(R.string.browse_delete_files_full_message))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingSeriesLocalDeletes = null
                        onDeleteLocalCopies(booksToDelete)
                        selectedBookIds = emptySet()
                    },
                    modifier = Modifier.testTag("confirm-delete-series-local-copies")
                ) { Text(stringResource(R.string.browse_delete_local)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingSeriesLocalDeletes = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
    PullToRefreshLayout(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("series_detail_pull_to_refresh")
    ) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = LocalLibraryCardSize.current.gridMinSize),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OrbitEyebrow(stringResource(R.string.browse_series))
                Text(displayedDetail.name, style = MaterialTheme.typography.headlineSmall)
                displayedDetail.authors.takeIf { it.isNotEmpty() }?.let {
                    Text(
                        stringResource(R.string.browse_by_authors, it.joinToString()),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    stringResource(
                        R.string.browse_series_books_read,
                        displayedDetail.bookCount,
                        displayedDetail.readCount
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LinearProgressIndicator(
                    progress = { completion.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                )
                readAction?.let { action ->
                    Button(
                        onClick = { onBookSelected(action.book) },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("series-read-action")
                    ) { Text(stringResource(action.label)) }
                }
                val showSeriesDownload = onBulkDownload != null &&
                    hasSelectableBulkDownloads(seriesDownloadCandidates)
                if (showSeriesDownload || seriesLocalCopies.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showSeriesDownload) {
                            OutlinedButton(
                                onClick = {
                                    seriesFileSelectionCandidates = null
                                seriesSelectedFileIds = defaultSeriesFileSelection(seriesDownloadCandidates)
                                    showSeriesFileSelection = true
                                },
                                enabled = seriesActiveFileIds.isEmpty(),
                                modifier = Modifier.testTag("download-series")
                            ) { Text(stringResource(R.string.browse_download_series)) }
                        }
                        if (seriesLocalCopies.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onDeleteLocalCopies(seriesLocalCopies) },
                                enabled = seriesActiveFileIds.isEmpty(),
                                modifier = Modifier.testTag("delete-series-local-copies")
                            ) { Text(stringResource(R.string.browse_delete_local_books)) }
                        }
                    }
                }
                downloadState?.let { downloads ->
                    CollectionDownloadProgressFor(
                        state = downloads,
                        fileIds = seriesProgressFileIds,
                        completedFileIds = seriesLocalCopies.mapNotNullTo(mutableSetOf()) { it.fileId },
                        modifier = Modifier.padding(top = 6.dp),
                        testTag = "series-download-progress"
                    )
                }
            }
        }
        if (detail.possibleGaps.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(
                        stringResource(
                            R.string.browse_possible_missing_positions,
                            detail.possibleGaps.joinToString { formatSeriesIndex(it) }
                        ),
                        modifier = Modifier.padding(14.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
        detail.firstBook?.let { first ->
            first.synopsis?.takeIf { it.isNotBlank() }?.let { synopsis ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    ExpandableDescription(
                        stringResource(R.string.browse_about_this_series),
                        plainText(synopsis)
                    )
                }
            }
            if (first.genres.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    DetailLabelGroup(
                        stringResource(R.string.browse_genres),
                        first.genres,
                        onGenreSelected
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            SeriesGroupingControls(
                groupingMode = groupingMode,
                onGroupingModeChange = onGroupingModeChange
            )
        }
        detail.firstBook?.let { first ->
            if (first.tags.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    DetailLabelGroup(
                        stringResource(R.string.browse_tags),
                        first.tags,
                        collapsible = true,
                        initiallyCollapsed = true
                    )
                }
            }
        }
        stickyHeader(key = "series-books-header", contentType = "series-books-header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(top = 6.dp, bottom = 8.dp)
            ) {
                Text(
                    stringResource(R.string.browse_books),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.testTag("series-books-header-label")
                )
                if (selectedBooks.isNotEmpty()) {
                    BookSelectionToolbar(
                        selectedBooks = selectedBooks,
                        onSelectAll = { selectedBookIds = displayedDetail.books.mapTo(linkedSetOf()) { it.id } },
                        onMarkAsStatus = onMarkAsStatus,
                        onMarkAsRead = { book ->
                            onMarkAsRead(book)
                            selectedBookIds = selectedBookIds - book.id
                        },
                        onMarkAsUnread = { book ->
                            onMarkAsUnread(book)
                            selectedBookIds = selectedBookIds - book.id
                        },
                        onDeleteLocalCopies = { booksToDelete ->
                            onDeleteLocalCopies(booksToDelete)
                        },
                        onDownloadSelected = onBulkDownload?.let {
                            { booksToDownload ->
                                val candidates = selectedBulkDownloadCandidates(
                                    seriesDownloadCandidates,
                                    booksToDownload
                                )
                                seriesFileSelectionCandidates = candidates
                                seriesSelectedFileIds = defaultSeriesFileSelection(candidates)
                                showSeriesFileSelection = true
                            }
                        },
                        onClearSelection = { selectedBookIds = emptySet() },
                        modifier = Modifier.testTag("series_selection_toolbar")
                    )
                }
            }
        }
        bookSections.forEach { section ->
            section.title?.let { title ->
                item(
                    key = "series-section-${section.key}",
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                    val sectionLabel = if (title == UNKNOWN_FORMAT_TITLE) {
                        stringResource(R.string.browse_unknown_format)
                    } else {
                        title
                    }
                    val canCollapse = bookSections.size > 1
                    val isCollapsed = section.key in collapsedBookSectionKeys
                    SeriesBookSectionHeader(
                        sectionKey = section.key,
                        label = sectionLabel,
                        collapsible = canCollapse,
                        collapsed = isCollapsed,
                        onToggle = {
                            collapsedBookSectionKeys = toggledSeriesSectionKeys(
                                collapsedBookSectionKeys,
                                section.key
                            )
                        }
                    )
                }
            }
            if (section.key !in collapsedBookSectionKeys) {
                gridItems(section.books, key = { "series-detail-${it.id}" }) { book ->
                    BookPosterCard(
                        book = book,
                        coverLoader = coverLoader,
                        onClick = {
                            if (selectedBookIds.isNotEmpty()) {
                                selectedBookIds = if (book.id in selectedBookIds) {
                                    selectedBookIds - book.id
                                } else {
                                    selectedBookIds + book.id
                                }
                            } else {
                                onBookSelected(book)
                            }
                        },
                        downloadState = downloadState.cardDownloadState(book),
                        onDownload = onDownload?.let { download -> { download(book) } },
                        onCancelDownload = onCancelDownload?.let { cancel -> { cancel(book) } },
                        onClearFailedDownload = onClearFailedDownload?.let { clear -> { clear(book) } },
                        onDeleteLocalCopy = { onDeleteLocalCopy(book) },
                        showSeriesIndex = true,
                        onMarkAsRead = { onMarkAsRead(book) },
                        onMarkAsUnread = { onMarkAsUnread(book) },
                        onMarkAsStatus = onMarkAsStatus?.let { mark ->
                            { statusBook, status -> mark(statusBook, status) }
                        },
                        isSelected = book.id in selectedBookIds,
                        onToggleSelection = {
                            selectedBookIds = if (book.id in selectedBookIds) {
                                selectedBookIds - book.id
                            } else {
                                selectedBookIds + book.id
                            }
                        },
                        useBookAspectRatioForSlot = true
                    )
                }
            }
        }
    }
    }
}

private const val DESCRIPTION_COLLAPSED_LINES = 4

@Composable
internal fun ExpandableDescription(
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember(body) { mutableStateOf(false) }
    var hasOverflow by remember(body) { mutableStateOf(false) }
    val toggle = { expanded = !expanded }
    val expandedStateDescription = stringResource(
        if (expanded) R.string.browse_expanded else R.string.browse_collapsed
    )
    val descriptionContentDescription = stringResource(
        R.string.browse_description_suffix,
        title
    )
    val toggleContentDescription = stringResource(
        if (expanded) R.string.browse_collapse_title else R.string.browse_expand_title_arg,
        title
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(
            text = body,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (hasOverflow) {
                        Modifier
                            .clickable(onClick = toggle)
                            .semantics {
                                contentDescription = descriptionContentDescription
                                stateDescription = expandedStateDescription
                            }
                    } else {
                        Modifier
                    }
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else DESCRIPTION_COLLAPSED_LINES,
            overflow = if (expanded) TextOverflow.Clip else TextOverflow.Ellipsis,
            onTextLayout = { layoutResult ->
                if (!expanded && layoutResult.hasVisualOverflow != hasOverflow) {
                    hasOverflow = layoutResult.hasVisualOverflow
                }
            }
        )
        if (hasOverflow) {
            TextButton(
                onClick = toggle,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.semantics {
                    contentDescription = toggleContentDescription
                }
            ) {
                Text(
                    if (expanded) {
                        stringResource(R.string.browse_collapse)
                    } else {
                        stringResource(R.string.browse_expand)
                    }
                )
            }
        }
    }
}

private fun plainText(value: String): String = Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString().trim()

private fun formatSeriesIndex(value: Double): String {
    return if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
}

private fun formatFileSize(bytes: Long): String {
    val megabytes = bytes / (1024.0 * 1024.0)
    return if (megabytes >= 1024.0) {
        String.format(java.util.Locale.US, "%.1f GB", megabytes / 1024.0)
    } else {
        String.format(java.util.Locale.US, "%.1f MB", megabytes)
    }
}

private fun formatDetailDuration(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}

@Composable
private fun SeriesCatalogSkeletonCard(modifier: Modifier = Modifier) {
    val placeholderColor = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(MaterialTheme.shapes.small)
                .background(placeholderColor)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .height(18.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(placeholderColor)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.54f)
                .height(14.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(placeholderColor)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.42f)
                .height(12.dp)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(placeholderColor)
        )
    }
}

@Composable
internal fun LoadingFeedRow(text: String) {
    Row(
        modifier = Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        Text(text)
    }
}

internal fun onDeckBooks(
    books: List<BookSummary>,
    limit: Int? = HOME_PREVIEW_LIMIT
): List<BookSummary> {
    return books
        .filter { !it.seriesName.isNullOrBlank() }
        .groupBy { it.seriesId ?: it.seriesName.orEmpty() }
        .values
        .mapNotNull { seriesBooks ->
            val ordered = seriesBooks.sortedWith(
                compareBy<BookSummary> { it.seriesIndex ?: Double.MAX_VALUE }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id }
            )
            if (ordered.none { it.readStatus == BookReadStatus.READ }) {
                return@mapNotNull null
            }
            ordered
                .firstOrNull { it.readStatus != BookReadStatus.READ }
                ?.takeUnless {
                    it.readStatus in setOf(BookReadStatus.READING, BookReadStatus.REREADING)
                }
        }
        .let { result -> limit?.let(result::take) ?: result }
}

internal fun visibleProviderOnDeckBooks(
    providerBooks: List<BookSummary>,
    currentBooks: List<BookSummary> = providerBooks
): List<BookSummary> = providerBooks
    .map { providerBook ->
        val currentMatches = currentProviderShelfBookMatches(providerBook, currentBooks)
        val currentBook = currentMatches.firstOrNull { it.shouldBeHiddenFromProviderOnDeck() }
            ?: currentMatches.firstOrNull()
        if (currentBook == null) providerBook else providerBook.copy(
            readStatus = currentBook.readStatus,
            isRead = currentBook.isRead
        )
    }
    .filterNot { book -> book.shouldBeHiddenFromProviderOnDeck() }

private fun currentProviderShelfBookMatches(
    providerBook: BookSummary,
    currentBooks: List<BookSummary>
): List<BookSummary> {
    val scopedCurrentBooks = providerBook.libraryId.takeIf(String::isNotBlank)?.let { libraryId ->
        currentBooks.filter { currentBook ->
            currentBook.libraryId.isBlank() || currentBook.libraryId == libraryId
        }
    } ?: currentBooks

    providerBook.fileId?.takeIf(String::isNotBlank)?.let { fileId ->
        scopedCurrentBooks.filter { it.fileId == fileId }
            .takeIf { it.isNotEmpty() }
            ?.let { return it }
    }
    return providerBook.id.takeIf(String::isNotBlank)
        ?.let { bookId -> scopedCurrentBooks.filter { it.id == bookId } }
        .orEmpty()
}

private fun BookSummary.shouldBeHiddenFromProviderOnDeck(): Boolean =
    isRead ||
        readStatus?.isCompletedStatus() == true ||
        readStatus == BookReadStatus.READING ||
        readStatus == BookReadStatus.REREADING

internal fun wantToReadBooks(
    books: List<BookSummary>,
    limit: Int? = HOME_PREVIEW_LIMIT
): List<BookSummary> {
    return books
        .filter { it.readStatus == BookReadStatus.WANT_TO_READ }
        .sortedWith(readingStateShelfComparator())
        .let { result -> limit?.let(result::take) ?: result }
}

internal fun currentlyReadingBooks(
    books: List<BookSummary>,
    limit: Int? = HOME_PREVIEW_LIMIT
): List<BookSummary> {
    return books
        .filter(::isCurrentlyReadingCandidate)
        .let(::sortCurrentlyReadingBooks)
        .let { result -> limit?.let(result::take) ?: result }
}

private fun isCurrentlyReadingCandidate(book: BookSummary): Boolean = when (book.readStatus) {
    BookReadStatus.READING,
    BookReadStatus.REREADING -> true
    null -> !book.isRead && book.hasReadingActivity() && book.isStillInProgress()
    else -> false
}

internal fun homeCurrentlyReadingBooks(
    books: List<BookSummary>,
    providerShelves: HomeShelfData,
    downloadedLocalBooks: List<BookSummary>,
    usesLocalBooksAsHome: Boolean
): List<BookSummary> = when {
    usesLocalBooksAsHome -> currentlyReadingBooks(downloadedLocalBooks, limit = null)
    providerShelves.providesBooks(HomeSection.CURRENTLY_READING) ->
        sortCurrentlyReadingBooks(providerShelves.booksBySection[HomeSection.CURRENTLY_READING].orEmpty())
    else -> currentlyReadingBooks(books, limit = null)
}

internal fun localBooksScreenCurrentlyReadingBooks(
    books: List<BookSummary>,
    showCurrentlyReading: Boolean
): List<BookSummary> = if (showCurrentlyReading) {
    currentlyReadingBooks(books, limit = null)
} else {
    emptyList()
}

internal fun homeCurrentlyReadingShelfBooks(
    books: List<BookSummary>,
    usesLocalBooksAsHome: Boolean
): List<BookSummary> = if (usesLocalBooksAsHome) books else books.take(HOME_PREVIEW_LIMIT)

internal fun homeLocalBooksGridPreview(
    books: List<BookSummary>,
    availableWidth: androidx.compose.ui.unit.Dp,
    cardWidth: androidx.compose.ui.unit.Dp,
    spacing: androidx.compose.ui.unit.Dp = 12.dp,
    rows: Int = 2
): List<BookSummary> {
    val rowCount = rows.coerceAtLeast(0)
    if (rowCount == 0) return emptyList()
    val columns = ((availableWidth + spacing) / (cardWidth + spacing)).toInt().coerceAtLeast(1)
    return books.take(columns * rowCount)
}

internal fun generatedOnDeckBooks(
    books: List<BookSummary>,
    enabled: Boolean,
    limit: Int? = HOME_PREVIEW_LIMIT
): List<BookSummary> = if (enabled) onDeckBooks(books, limit) else emptyList()

/** Keeps the full Home catalog behind the Recently updated series preview and See all views. */
internal fun homeSeriesSeeAllSourceBooks(
    section: HomeSection,
    completeCatalog: List<BookSummary>,
    fetchedRecentPage: List<BookSummary>
): List<BookSummary> = if (section == HomeSection.RECENTLY_UPDATED_SERIES) {
    completeCatalog
} else {
    fetchedRecentPage
}

internal fun sortCurrentlyReadingBooks(books: List<BookSummary>): List<BookSummary> =
    books.sortedWith(
        compareByDescending<BookSummary> { it.lastReadAtMillis != null }
            .thenByDescending { it.lastReadAtMillis ?: 0L }
            .thenBy { it.currentlyReadingTieOrder ?: Int.MAX_VALUE }
            .thenBy { it.libraryId }
            .thenBy { it.id }
    )

internal fun recentlyReadBooks(
    books: List<BookSummary>,
    limit: Int? = HOME_PREVIEW_LIMIT
): List<BookSummary> {
    return books
        .filter {
            it.readStatus == BookReadStatus.READ ||
                it.readStatus == BookReadStatus.SKIMMED
        }
        .sortedWith(readingStateShelfComparator())
        .let { result -> limit?.let(result::take) ?: result }
}

private fun readingStateShelfComparator(): Comparator<BookSummary> =
    compareByDescending<BookSummary> { it.lastReadAtMillis ?: 0L }
        .thenByDescending { it.updatedAtMillis ?: 0L }
        .thenBy { it.title.lowercase() }

private fun BookSummary.hasReadingActivity(): Boolean {
    return (progressPercent ?: 0f) > 0f ||
        (progressPositionMs ?: 0L) > 0L ||
        (progressPageIndex ?: 0) > 0 ||
        !progressLabel.isNullOrBlank() ||
        lastReadAtMillis != null
}

private fun BookSummary.isStillInProgress(): Boolean {
    return when {
        progressPercent != null -> progressPercent < 99.5f
        else -> !isRead
    }
}

internal fun librarySeriesCount(
    totalBooks: Int?,
    loadedBookCount: Int,
    serverSeriesTotal: Int?,
    loadedSeriesCount: Int
): Int? {
    return serverSeriesTotal ?: loadedSeriesCount.takeIf {
        totalBooks == null || loadedBookCount >= totalBooks
    }
}

internal fun homeSeriesSummaries(
    books: List<BookSummary>,
    useUpdatedAt: Boolean,
    preferBookOrbitImportSequence: Boolean = false
): List<SeriesSummary> {
    val grouped = books
        .filter { !it.seriesName.isNullOrBlank() }
        .groupBy { it.seriesId ?: it.seriesName.orEmpty() }
    return grouped.mapNotNull { (seriesKey, members) ->
        val introductionOrder = seriesIntroductionOrder(members, preferBookOrbitImportSequence)
        val representative = (
            if (useUpdatedAt) {
                members.maxByOrNull { it.updatedAtMillis ?: 0L }
            } else if (introductionOrder.importSequence != null) {
                members.minByOrNull { it.bookOrbitImportSequence() ?: Long.MAX_VALUE }
            } else {
                members.minByOrNull { it.addedAtMillis ?: Long.MAX_VALUE }
            }
        ) ?: return@mapNotNull null
        val timestamp = if (useUpdatedAt) representative.updatedAtMillis else representative.addedAtMillis
        if (timestamp == null && (useUpdatedAt || introductionOrder.importSequence == null)) return@mapNotNull null
        val name = representative.seriesName.orEmpty()
        val summary = SeriesSummary(
            id = seriesKey,
            name = name,
            authors = members.mapNotNull { it.author?.takeIf(String::isNotBlank) }.distinct(),
            bookCount = members.size,
            readCount = members.count { it.isRead || it.readStatus in setOf(BookReadStatus.READ, BookReadStatus.SKIMMED) },
            coverUrl = representative.coverUrl,
            coverBookId = representative.id,
            coverAspectRatio = representative.coverAspectRatio,
            lastAddedAtMillis = timestamp,
            availableFormats = normalizedAvailableFormats(
                members.flatMap { book ->
                    book.availableFormats.map { it to MediaKind.UNKNOWN }
                        .ifEmpty { listOf(book.format to book.mediaKind) }
                }
            )
        )
        summary to if (useUpdatedAt) {
            SeriesIntroductionOrder(fallbackAddedAtMillis = timestamp)
        } else {
            introductionOrder
        }
    }.sortedWith { (leftSummary, leftOrder), (rightSummary, rightOrder) ->
        compareSeriesIntroductionOrder(leftOrder, rightOrder)
            .takeUnless { it == 0 }
            ?: compareValues(leftSummary.name.lowercase(), rightSummary.name.lowercase())
    }.map { (summary, _) -> summary }
}

internal fun homeSeriesPreview(
    series: List<SeriesSummary>,
    books: List<BookSummary>? = null,
    limit: Int = HOME_PREVIEW_LIMIT,
    preferBookOrbitImportSequence: Boolean = false
): List<SeriesSummary> {
    val uniqueSeries = series.groupBy { it.id }
        .values
        .mapNotNull { entries -> entries.maxByOrNull { it.lastAddedAtMillis ?: 0L } }
    val introductionOrderBySeries = books?.let { sourceBooks ->
        seriesIntroductionOrdersByKey(sourceBooks, preferBookOrbitImportSequence)
    }.orEmpty()
    return uniqueSeries
        .mapNotNull { summary ->
            val order = if (books == null) {
                SeriesIntroductionOrder(fallbackAddedAtMillis = summary.lastAddedAtMillis)
            } else {
                introductionOrderBySeries[summary.id]
                    ?: introductionOrderBySeries[summary.name.trim()]
                    ?: return@mapNotNull null
            }
            if (order.importSequence == null && order.fallbackAddedAtMillis == null) null else summary to order
        }
        .sortedWith { (leftSummary, leftOrder), (rightSummary, rightOrder) ->
            compareSeriesIntroductionOrder(leftOrder, rightOrder)
                .takeUnless { it == 0 }
                ?: compareValues(leftSummary.name.lowercase(), rightSummary.name.lowercase())
        }
        .map { (summary, _) -> summary }
        .take(limit)
}

internal fun homeSeriesShelfItems(
    series: List<SeriesSummary>,
    books: List<BookSummary>,
    limit: Int = Int.MAX_VALUE,
    preferBookOrbitImportSequence: Boolean = false
): List<Pair<String, BookSummary>> = homeSeriesPreview(
    enrichSeriesCoverAspects(enrichSeriesAvailableFormats(series, books), books),
    books = books,
    limit = limit,
    preferBookOrbitImportSequence = preferBookOrbitImportSequence
).map { item -> item.name to item.asShelfBook() }

private data class SeriesIntroductionOrder(
    val importSequence: Long? = null,
    val fallbackAddedAtMillis: Long? = null
)

private fun BookSummary.bookOrbitImportSequence(): Long? = id.toLongOrNull()?.takeIf { it >= 0L }

private fun seriesIntroductionOrder(
    members: List<BookSummary>,
    preferBookOrbitImportSequence: Boolean
): SeriesIntroductionOrder = SeriesIntroductionOrder(
    importSequence = if (preferBookOrbitImportSequence) {
        members.mapNotNull(BookSummary::bookOrbitImportSequence).minOrNull()
    } else {
        null
    },
    fallbackAddedAtMillis = members.mapNotNull(BookSummary::addedAtMillis).minOrNull()
)

private fun seriesIntroductionOrdersByKey(
    books: List<BookSummary>,
    preferBookOrbitImportSequence: Boolean
): Map<String, SeriesIntroductionOrder> {
    val membersByKey = mutableMapOf<String, MutableList<BookSummary>>()
    books.forEach { book ->
        val keys = listOfNotNull(
            book.seriesId?.takeIf(String::isNotBlank),
            book.seriesName?.trim()?.takeIf(String::isNotBlank)
        ).distinct()
        keys.forEach { key -> membersByKey.getOrPut(key) { mutableListOf() }.add(book) }
    }
    return membersByKey.mapValues { (_, members) ->
        seriesIntroductionOrder(members, preferBookOrbitImportSequence)
    }
}

private fun compareSeriesIntroductionOrder(
    left: SeriesIntroductionOrder,
    right: SeriesIntroductionOrder
): Int = when {
    left.importSequence != null && right.importSequence != null ->
        compareValues(right.importSequence, left.importSequence)
    left.importSequence != null -> -1
    right.importSequence != null -> 1
    else -> compareValues(
        right.fallbackAddedAtMillis ?: Long.MIN_VALUE,
        left.fallbackAddedAtMillis ?: Long.MIN_VALUE
    )
}

private fun SeriesSummary.asShelfBook(): BookSummary = BookSummary(
    libraryId = "series",
    id = id,
    fileId = null,
    title = name,
    coverUrl = coverUrl,
    seriesId = id,
    seriesName = name,
    author = authors.joinToString().takeIf { it.isNotBlank() },
    availableFormats = availableFormats,
    coverAspectRatio = coverAspectRatio
)

internal fun recentSeries(
    books: List<BookSummary>,
    useUpdatedAt: Boolean,
    limit: Int? = HOME_PREVIEW_LIMIT
): List<Pair<String, BookSummary>> {
    return books
        .filter { !it.seriesName.isNullOrBlank() }
        .groupBy { it.seriesId ?: it.seriesName.orEmpty() }
        .mapNotNull { (_, seriesBooks) ->
            val timestamped = seriesBooks.maxByOrNull {
                if (useUpdatedAt) it.updatedAtMillis ?: 0L else it.addedAtMillis ?: 0L
            } ?: return@mapNotNull null
            val timestamp = if (useUpdatedAt) timestamped.updatedAtMillis else timestamped.addedAtMillis
            if (timestamp == null) null else timestamped.seriesName.orEmpty() to timestamped
        }
        .sortedByDescending { (_, book) -> if (useUpdatedAt) book.updatedAtMillis else book.addedAtMillis }
        .let { result -> limit?.let(result::take) ?: result }
}

@Composable
private fun nativeBookStatus(book: BookSummary, offline: Boolean): String {
    return when {
        book.isDownloaded -> stringResource(R.string.browse_downloaded)
        offline -> stringResource(R.string.browse_online_only)
        book.isRead -> stringResource(R.string.browse_read)
        !book.progressLabel.isNullOrBlank() -> book.progressLabel
        !book.format.isNullOrBlank() -> book.format.uppercase()
        else -> book.mediaKind.name.lowercase().replaceFirstChar { it.uppercase() }
    }
}

@Composable
internal fun bookDetailGroupProgressLabel(progress: AvailableFileGroupDownloadProgress): String {
    val files = stringResource(
        R.string.browse_group_progress_files,
        progress.downloadedFileCount,
        progress.totalFileCount
    )
    val bytes = progress.totalKnownBytes?.let { total ->
        "${formatFileSize(progress.downloadedKnownBytes ?: 0L)} / ${formatFileSize(total)}"
    }
    return listOfNotNull(files, bytes).joinToString(" · ")
}

@Composable
private fun bookDetailIdentityStatus(
    book: BookSummary,
    offline: Boolean,
    groupProgress: AvailableFileGroupDownloadProgress? = null,
    isDownloading: Boolean = false
): String {
    val format = book.format?.takeIf { it.isNotBlank() }?.uppercase()
        ?: book.mediaKind.name.lowercase().replaceFirstChar { it.uppercase() }
    val downloadingLabel = stringResource(R.string.browse_downloading)
    val downloadedLabel = stringResource(R.string.browse_downloaded)
    val downloadState = groupProgress?.state?.let {
        when (it) {
            AvailableFileGroupDownloadState.NOT_DOWNLOADED ->
                stringResource(R.string.browse_not_downloaded)
            AvailableFileGroupDownloadState.PARTIAL ->
                stringResource(R.string.browse_partially_downloaded)
            AvailableFileGroupDownloadState.COMPLETE -> downloadedLabel
        }
    }
    return when {
        groupProgress != null && isDownloading -> stringResource(
            R.string.browse_format_status,
            format,
            downloadingLabel
        )
        downloadState != null -> stringResource(
            R.string.browse_format_status,
            format,
            downloadState
        )
        book.isDownloaded -> stringResource(
            R.string.browse_format_status,
            format,
            downloadedLabel
        )
        offline -> stringResource(R.string.browse_online_only)
        else -> format
    }
}
