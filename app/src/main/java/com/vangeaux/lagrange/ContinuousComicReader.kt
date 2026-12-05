package com.vangeaux.lagrange

import androidx.compose.ui.res.stringResource

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

internal enum class ContinuousComicTapAction {
    PREVIOUS,
    NEXT,
    MENU
}

internal const val MAX_CONTINUOUS_COMIC_BITMAP_PIXELS = 16_000_000L
internal const val CONTINUOUS_COMIC_PREFETCH_PAGE_COUNT = 2
internal const val CONTINUOUS_COMIC_TRANSITION_GROUP_GAP_DP = 2f
internal const val CONTINUOUS_COMIC_TRANSITION_CONTENT_TOP_FRACTION = 0.12f
internal fun continuousComicTransitionTopOffsetDp(viewportHeightDp: Float): Float =
    viewportHeightDp.coerceAtLeast(0f) * CONTINUOUS_COMIC_TRANSITION_CONTENT_TOP_FRACTION
internal data class ContinuousComicVisibleItem(
    val index: Int,
    val offset: Int,
    val size: Int,
    val streamPageIndex: Int? = index
)

internal enum class ContinuousComicScrollDirection { FORWARD, BACKWARD }

internal enum class ContinuousComicTransitionHeadingLabel { FINISHED, NEXT, PREVIOUS, CURRENT }

internal data class ContinuousComicTransitionHeading(
    val label: ContinuousComicTransitionHeadingLabel,
    val title: String
)

internal fun continuousComicTransitionHeadings(
    previousTitle: String,
    nextTitle: String,
    direction: ContinuousComicScrollDirection
): List<ContinuousComicTransitionHeading> = when (direction) {
    ContinuousComicScrollDirection.FORWARD -> listOf(
        ContinuousComicTransitionHeading(ContinuousComicTransitionHeadingLabel.FINISHED, previousTitle),
        ContinuousComicTransitionHeading(ContinuousComicTransitionHeadingLabel.NEXT, nextTitle)
    )
    ContinuousComicScrollDirection.BACKWARD -> listOf(
        ContinuousComicTransitionHeading(ContinuousComicTransitionHeadingLabel.PREVIOUS, previousTitle),
        ContinuousComicTransitionHeading(ContinuousComicTransitionHeadingLabel.CURRENT, nextTitle)
    )
}

internal fun continuousComicScrollDirection(
    previousRowIndex: Int,
    previousScrollOffset: Int,
    currentRowIndex: Int,
    currentScrollOffset: Int
): ContinuousComicScrollDirection? = when {
    currentRowIndex > previousRowIndex -> ContinuousComicScrollDirection.FORWARD
    currentRowIndex < previousRowIndex -> ContinuousComicScrollDirection.BACKWARD
    currentScrollOffset > previousScrollOffset -> ContinuousComicScrollDirection.FORWARD
    currentScrollOffset < previousScrollOffset -> ContinuousComicScrollDirection.BACKWARD
    else -> null
}

internal fun continuousComicVisiblePageIndex(
    visibleItems: List<ContinuousComicVisibleItem>,
    viewportStart: Int,
    viewportEnd: Int
): Int? = visibleItems
    .map { item ->
        val visibleStart = maxOf(item.offset, viewportStart)
        val visibleEnd = minOf(item.offset + item.size, viewportEnd)
        item to (visibleEnd - visibleStart).coerceAtLeast(0)
    }
    .filter { (item, visiblePixels) -> item.streamPageIndex != null && visiblePixels > 0 }
    .maxWithOrNull(
        compareBy<Pair<ContinuousComicVisibleItem, Int>> { it.second }
            .thenByDescending { it.first.index }
    )
    ?.first
    ?.streamPageIndex

internal fun continuousComicTapAction(
    x: Float,
    width: Float,
    readingDirection: LibraryReadingDirection,
    y: Float = 0f,
    height: Float = 1f,
    layout: ReaderTapZoneLayout = ReaderTapZoneLayout.CURRENT_EDGES,
    invertMode: ReaderTapZoneInvertMode = ReaderTapZoneInvertMode.NONE
): ContinuousComicTapAction {
    return when (
        readerTapZoneAction(
            x = x,
            y = y,
            width = width,
            height = height,
            layout = layout,
            readingDirection = readingDirection,
            invertMode = invertMode
        )
    ) {
        ReaderTapZoneAction.PREVIOUS -> ContinuousComicTapAction.PREVIOUS
        ReaderTapZoneAction.NEXT -> ContinuousComicTapAction.NEXT
        ReaderTapZoneAction.MENU -> ContinuousComicTapAction.MENU
    }
}

internal fun continuousComicTapAction(
    position: Offset,
    size: IntSize,
    readingDirection: LibraryReadingDirection,
    layout: ReaderTapZoneLayout,
    invertMode: ReaderTapZoneInvertMode
): ContinuousComicTapAction = continuousComicTapAction(
    x = position.x,
    y = position.y,
    width = size.width.toFloat(),
    height = size.height.toFloat(),
    readingDirection = readingDirection,
    layout = layout,
    invertMode = invertMode
)

internal fun decodeContinuousComicPage(bytes: ByteArray, targetWidthPx: Int): Bitmap? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = continuousComicSampleSize(
            sourceWidth = bounds.outWidth,
            sourceHeight = bounds.outHeight,
            targetWidthPx = targetWidthPx
        )
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

internal fun continuousComicSampleSize(
    sourceWidth: Int,
    sourceHeight: Int,
    targetWidthPx: Int
): Int {
    if (sourceWidth <= 0 || sourceHeight <= 0) return 1
    val targetWidth = targetWidthPx.coerceAtLeast(1)
    var sample = 1
    while (
        sample <= Int.MAX_VALUE / 2 &&
        sourceWidth / (sample * 2) >= targetWidth
    ) {
        sample *= 2
    }
    while (
        sample <= Int.MAX_VALUE / 2 &&
        (sourceWidth / sample).toLong() * (sourceHeight / sample).toLong() >
            MAX_CONTINUOUS_COMIC_BITMAP_PIXELS
    ) {
        sample *= 2
    }
    return sample
}

private sealed interface ContinuousComicPageState {
    data object Loading : ContinuousComicPageState
    data class Loaded(val bitmap: Bitmap) : ContinuousComicPageState
    data object Failed : ContinuousComicPageState
}

@Composable
internal fun ContinuousComicReader(
    readerItems: List<ContinuousComicReaderItem>,
    initialPage: Int,
    pageGapDp: Float,
    readingDirection: LibraryReadingDirection,
    tapZoneLayout: ReaderTapZoneLayout = ReaderTapZoneLayout.CURRENT_EDGES,
    tapZoneInvertMode: ReaderTapZoneInvertMode = ReaderTapZoneInvertMode.NONE,
    cachedPage: (pageIndex: Int, targetWidthPx: Int) -> Bitmap?,
    cachedPageAspectRatio: (pageIndex: Int, targetWidthPx: Int) -> Float?,
    loadPage: suspend (pageIndex: Int, targetWidthPx: Int) -> Bitmap?,
    onPageChanged: (Int) -> Unit,
    onTap: (ContinuousComicTapAction) -> Unit,
    onLongPress: (pageIndex: Int, bitmap: Bitmap) -> Unit,
    onListStateAvailable: (LazyListState?) -> Unit,
    modifier: Modifier = Modifier
) {
    val initialRowIndex = continuousComicReaderRowIndexForStreamPage(readerItems, initialPage) ?: 0
    val streamPageCount = remember(readerItems) {
        readerItems.count { it is ContinuousComicReaderItem.Page }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialRowIndex)
    var scrollDirection by remember {
        androidx.compose.runtime.mutableStateOf(ContinuousComicScrollDirection.FORWARD)
    }
    DisposableEffect(listState) {
        onListStateAvailable(listState)
        onDispose { onListStateAvailable(null) }
    }
    LaunchedEffect(listState, readerItems) {
        var previousRowIndex = listState.firstVisibleItemIndex
        var previousScrollOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (currentRowIndex, currentScrollOffset) ->
                continuousComicScrollDirection(
                    previousRowIndex,
                    previousScrollOffset,
                    currentRowIndex,
                    currentScrollOffset
                )?.let { scrollDirection = it }
                previousRowIndex = currentRowIndex
                previousScrollOffset = currentScrollOffset
            }
    }
    LaunchedEffect(listState, readerItems) {
        snapshotFlow {
            val layout = listState.layoutInfo
            continuousComicVisiblePageIndex(
                visibleItems = layout.visibleItemsInfo.map { item ->
                    ContinuousComicVisibleItem(
                        index = item.index,
                        offset = item.offset,
                        size = item.size,
                        streamPageIndex = continuousComicStreamPageIndexAtRow(readerItems, item.index)
                    )
                },
                viewportStart = layout.viewportStartOffset,
                viewportEnd = layout.viewportEndOffset
            )
        }
            .distinctUntilChanged()
            .collect { streamPageIndex -> streamPageIndex?.let(onPageChanged) }
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val targetWidthPx = with(LocalDensity.current) { maxWidth.roundToPx() }
        LaunchedEffect(listState, targetWidthPx, readerItems) {
            snapshotFlow { listState.firstVisibleItemIndex }
                .distinctUntilChanged()
                .collectLatest { firstVisibleRow ->
                    val prefetchPages = continuousComicPrefetchPageIndices(
                        readerItems,
                        firstVisibleRow,
                        CONTINUOUS_COMIC_PREFETCH_PAGE_COUNT,
                        streamPageCount
                    )
                    coroutineScope {
                        prefetchPages.distinct().map { pageIndex ->
                            async(Dispatchers.IO) {
                                runCatching { loadPage(pageIndex, targetWidthPx) }
                            }
                        }.awaitAll()
                    }
                }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(pageGapDp.coerceIn(0f, MAX_READER_PAGE_GAP_DP).dp)
        ) {
            items(readerItems, key = ContinuousComicReaderItem::key) { item ->
                when (item) {
                    is ContinuousComicReaderItem.Page -> ContinuousComicPage(
                        pageIndex = item.streamIndex,
                        targetWidthPx = targetWidthPx,
                        cachedPage = cachedPage,
                        cachedPageAspectRatio = cachedPageAspectRatio,
                        loadPage = loadPage,
                        onTap = { position, size ->
                            onTap(
                                continuousComicTapAction(
                                    position = position,
                                    size = size,
                                    readingDirection = readingDirection,
                                    layout = tapZoneLayout,
                                    invertMode = tapZoneInvertMode
                                )
                            )
                        },
                        onLongPress = { bitmap -> onLongPress(item.streamIndex, bitmap) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    is ContinuousComicReaderItem.Transition -> ContinuousComicTransitionPage(
                        previousTitle = item.previousTitle,
                        nextTitle = item.nextTitle,
                        direction = scrollDirection,
                        readingDirection = readingDirection,
                        tapZoneLayout = tapZoneLayout,
                        tapZoneInvertMode = tapZoneInvertMode,
                        onTap = onTap,
                        contentTopOffsetDp = continuousComicTransitionTopOffsetDp(maxHeight.value),
                        modifier = Modifier.fillMaxWidth().height(maxHeight)
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinuousComicTransitionPage(
    previousTitle: String,
    nextTitle: String,
    direction: ContinuousComicScrollDirection,
    readingDirection: LibraryReadingDirection,
    tapZoneLayout: ReaderTapZoneLayout,
    tapZoneInvertMode: ReaderTapZoneInvertMode,
    onTap: (ContinuousComicTapAction) -> Unit,
    contentTopOffsetDp: Float,
    modifier: Modifier = Modifier
) {
    val headings = continuousComicTransitionHeadings(previousTitle, nextTitle, direction)
    Column(
        modifier = modifier
            .pointerInput(readingDirection, tapZoneLayout, tapZoneInvertMode) {
                detectTapGestures(onTap = { position ->
                    onTap(
                        continuousComicTapAction(
                            position = position,
                            size = size,
                            readingDirection = readingDirection,
                            layout = tapZoneLayout,
                            invertMode = tapZoneInvertMode
                        )
                    )
                })
            }
            .background(Color(0xFF101010))
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Spacer(Modifier.height(contentTopOffsetDp.dp))
        headings.forEachIndexed { index, heading ->
            if (index > 0) Spacer(Modifier.height(CONTINUOUS_COMIC_TRANSITION_GROUP_GAP_DP.dp))
            val label = when (heading.label) {
                ContinuousComicTransitionHeadingLabel.FINISHED -> R.string.comic_transition_finished
                ContinuousComicTransitionHeadingLabel.NEXT -> R.string.comic_transition_next
                ContinuousComicTransitionHeadingLabel.PREVIOUS -> R.string.comic_transition_previous
                ContinuousComicTransitionHeadingLabel.CURRENT -> R.string.comic_transition_current
            }
            Text(
                text = stringResource(label),
                color = Color(0xFFB0B0B0),
                style = androidx.compose.material3.MaterialTheme.typography.titleMedium
            )
            Text(
                text = heading.title,
                color = Color.White,
                style = androidx.compose.material3.MaterialTheme.typography.headlineSmall
            )
        }
    }
}

@Composable
private fun ContinuousComicPage(
    pageIndex: Int,
    targetWidthPx: Int,
    cachedPage: (pageIndex: Int, targetWidthPx: Int) -> Bitmap?,
    cachedPageAspectRatio: (pageIndex: Int, targetWidthPx: Int) -> Float?,
    loadPage: suspend (pageIndex: Int, targetWidthPx: Int) -> Bitmap?,
    onTap: (position: Offset, size: IntSize) -> Unit,
    onLongPress: (Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    var retryKey by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val cachedBitmap = cachedPage(pageIndex, targetWidthPx)
    val knownAspectRatio = cachedBitmap
        ?.let { bitmap -> bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1) }
        ?: cachedPageAspectRatio(pageIndex, targetWidthPx)
    val placeholderModifier = knownAspectRatio
        ?.takeIf { ratio -> ratio.isFinite() && ratio > 0f }
        ?.let { ratio -> modifier.aspectRatio(ratio) }
    val state by produceState<ContinuousComicPageState>(
        initialValue = cachedBitmap
            ?.let(ContinuousComicPageState::Loaded)
            ?: ContinuousComicPageState.Loading,
        pageIndex,
        targetWidthPx,
        retryKey
    ) {
        value = withContext(Dispatchers.IO) {
            cachedPage(pageIndex, targetWidthPx)
                ?: runCatching { loadPage(pageIndex, targetWidthPx) }.getOrNull()
        }
            ?.let { bitmap -> ContinuousComicPageState.Loaded(bitmap) }
            ?: ContinuousComicPageState.Failed
    }
    when (val pageState = state) {
        ContinuousComicPageState.Loading -> Box(
            modifier = placeholderModifier ?: modifier.padding(vertical = 96.dp),
            contentAlignment = Alignment.Center
        ) { CircularProgressIndicator(color = Color.White) }
        is ContinuousComicPageState.Loaded -> Image(
            bitmap = pageState.bitmap.asImageBitmap(),
            contentDescription = stringResource(R.string.reader_page_number, pageIndex + 1),
            contentScale = ContentScale.FillWidth,
            modifier = modifier.pointerInput(pageIndex) {
                detectTapGestures(
                    onTap = { position -> onTap(position, size) },
                    onLongPress = { onLongPress(pageState.bitmap) }
                )
            }
        )
        ContinuousComicPageState.Failed -> Box(
            modifier = placeholderModifier ?: modifier.padding(vertical = 72.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.chrome_page_load_failed, pageIndex + 1), color = Color.White)
                androidx.compose.material3.TextButton(onClick = { retryKey++ }) { Text(stringResource(R.string.common_retry)) }
            }
        }
    }
}
