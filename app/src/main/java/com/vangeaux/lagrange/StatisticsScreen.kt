package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private data class StatisticsUiCacheKey(
    val scope: String,
    val cacheRevision: Long
)

private val statisticsUiCache = UiContentCache<StatisticsUiCacheKey, UserStatistics>(4)

internal suspend fun preloadStatisticsScreenCache(
    loader: suspend () -> UserStatistics,
    scope: String,
    cacheRevision: Long
) {
    val key = StatisticsUiCacheKey(scope, cacheRevision)
    if (statisticsUiCache.get(key) != null) return
    val result = withContext(Dispatchers.IO) { loader() }
    if (result.status != UserStatisticsStatus.ERROR) statisticsUiCache.put(key, result)
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun StatisticsScreen(
    loader: suspend () -> UserStatistics,
    dayDetailLoader: suspend (String) -> UserReadingDayDetail,
    modifier: Modifier = Modifier,
    cacheKey: String = "default",
    cacheRevision: Long = 0L,
    contentAvailableHint: Boolean? = null
) {
    var reloadKey by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(false) }
    val initialCacheKey = StatisticsUiCacheKey(cacheKey, cacheRevision)
    var lastSuccessful by remember(cacheKey, cacheRevision) {
        mutableStateOf(statisticsUiCache.get(initialCacheKey))
    }
    val statistics by produceState<UserStatistics?>(
        initialValue = lastSuccessful ?: if (contentAvailableHint == false) {
            UserStatistics(status = UserStatisticsStatus.UNSUPPORTED)
        } else {
            null
        },
        cacheKey,
        cacheRevision,
        reloadKey,
        contentAvailableHint
    ) {
        if (contentAvailableHint == false && lastSuccessful == null) {
            value = UserStatistics(status = UserStatisticsStatus.UNSUPPORTED)
            isRefreshing = false
            return@produceState
        }
        val previous = value
        try {
            val result = UiCacheForegroundLoads.run {
                withContext(Dispatchers.IO) { loader() }
            }
            if (result.status != UserStatisticsStatus.ERROR) {
                lastSuccessful = result
                statisticsUiCache.put(initialCacheKey, result)
            }
            value = if (result.status != UserStatisticsStatus.AVAILABLE &&
                previous?.status == UserStatisticsStatus.AVAILABLE
            ) {
                previous
            } else {
                result
            }
        } finally {
            isRefreshing = false
        }
    }
    val onRefresh: () -> Unit = {
        if (!isRefreshing) {
            isRefreshing = true
            reloadKey += 1
        }
    }
    val showSkeleton = rememberDelayedSkeletonVisible(statistics == null)

    PullToRefreshLayout(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier
            .fillMaxSize()
            .testTag("statistics_pull_to_refresh")
    ) {
        when (val loaded = statistics) {
            null -> if (showSkeleton) {
                CatalogLoadingPlaceholder(Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize())
            }
            else -> when (loaded.status) {
                UserStatisticsStatus.UNSUPPORTED -> StatisticsCenteredState(Modifier.fillMaxSize()) {
                    Icon(Icons.Default.Insights, contentDescription = null)
                    Text(stringResource(R.string.secondary_statistics_unavailable))
                }
                UserStatisticsStatus.ERROR -> StatisticsCenteredState(Modifier.fillMaxSize()) {
                    Text(
                        stringResource(R.string.secondary_statistics_error),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Button(onClick = onRefresh) { Text(stringResource(R.string.secondary_try_again)) }
                }
                UserStatisticsStatus.AVAILABLE -> StatisticsContent(
                    loaded,
                    dayDetailLoader,
                    Modifier.fillMaxSize()
                )
            }
        }
    }
}

internal fun recentDailyReadingDescending(
    dailyReading: List<UserDailyReadingStat>
): List<UserDailyReadingStat> = dailyReading.sortedByDescending { it.day }.take(30)

@Composable
private fun StatisticsContent(
    statistics: UserStatistics,
    dayDetailLoader: suspend (String) -> UserReadingDayDetail,
    modifier: Modifier
) {
    val summary = statistics.summary
    val displayedDailyReading = remember(statistics.dailyReading) {
        recentDailyReadingDescending(statistics.dailyReading)
    }
    var expandedDay by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(expandedDay) {
        val day = expandedDay ?: return@LaunchedEffect
        val dayPosition = displayedDailyReading.indexOfFirst { it.day == day }
        if (dayPosition >= 0) {
            val itemIndex = 3 + (if (statistics.readingYear != null) 1 else 0) + dayPosition
            listState.animateScrollToItem(itemIndex)
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().testTag("statistics_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(stringResource(R.string.secondary_statistics_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.secondary_statistics_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (summary == null) {
            item { Text(stringResource(R.string.secondary_statistics_no_summary)) }
        } else {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            stringResource(R.string.secondary_statistics_library_progress),
                            style = MaterialTheme.typography.titleMedium
                        )
                        StatisticRow(stringResource(R.string.secondary_statistics_tracked_books), summary.trackedBooks.toString())
                        StatisticRow(stringResource(R.string.secondary_statistics_started), summary.startedBooks.toString())
                        StatisticRow(stringResource(R.string.secondary_statistics_in_progress), summary.inProgressBooks.toString())
                        StatisticRow(stringResource(R.string.secondary_statistics_completed), summary.completedBooks.toString())
                        Text(
                            stringResource(
                                R.string.secondary_statistics_mean_progress,
                                formatStatisticPercent(summary.meanProgressPercent)
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        LinearProgressIndicator(
                            progress = { (summary.meanProgressPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
        statistics.readingYear?.let { year ->
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            stringResource(R.string.secondary_statistics_last_12_months),
                            style = MaterialTheme.typography.titleMedium
                        )
                        StatisticRow(
                            stringResource(R.string.secondary_statistics_reading_time),
                            statisticDurationLabel(year.totalSeconds)
                        )
                        StatisticRow(
                            stringResource(R.string.secondary_statistics_finished_books),
                            year.finishedCount.toString()
                        )
                        StatisticRow(
                            stringResource(R.string.secondary_statistics_days_read),
                            year.daysRead.toString()
                        )
                        StatisticRow(
                            stringResource(R.string.secondary_statistics_current_streak),
                            pluralStringResource(R.plurals.secondary_statistics_days_count, year.currentStreak, year.currentStreak)
                        )
                        StatisticRow(
                            stringResource(R.string.secondary_statistics_longest_streak),
                            pluralStringResource(R.plurals.secondary_statistics_days_count, year.longestStreak, year.longestStreak)
                        )
                    }
                }
            }
        }
        item {
            Text(stringResource(R.string.secondary_statistics_daily_reading), style = MaterialTheme.typography.titleMedium)
        }
        if (statistics.dailyReading.isEmpty()) {
            item { Text(stringResource(R.string.secondary_statistics_no_daily_reading)) }
        } else {
            items(displayedDailyReading, key = { it.day }) { day ->
                DailyReadingCard(
                    day = day,
                    detailLoader = dayDetailLoader,
                    expanded = expandedDay == day.day,
                    onToggle = { expandedDay = if (expandedDay == day.day) null else day.day }
                )
            }
        }
    }
}

@Composable
private fun DailyReadingCard(
    day: UserDailyReadingStat,
    detailLoader: suspend (String) -> UserReadingDayDetail,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    var retryKey by remember(day.day) { mutableIntStateOf(0) }
    val detail by produceState<UserReadingDayDetail?>(null, day.day, expanded, retryKey) {
        if (!expanded) {
            value = null
            return@produceState
        }
        value = try {
            detailLoader(day.day)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Exception) {
            UserReadingDayDetail(day.day, null, 0L, 0L, emptyList(), ReadingDayDetailStatus.ERROR)
        }
    }

    Card(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth().testTag("statistics_day_${day.day}")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(day.day, style = MaterialTheme.typography.bodyLarge)
                    if (day.sessionsCount != null) {
                        Text(
                            pluralStringResource(R.plurals.secondary_statistics_sessions_count, day.sessionsCount, day.sessionsCount),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text(
                            stringResource(R.string.secondary_statistics_reading_events, day.eventsCount),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(statisticDurationLabel(day.readingSeconds))
                    day.listeningSeconds?.takeIf { it > 0 }?.let { listeningSeconds ->
                        Text(
                            stringResource(
                                R.string.secondary_statistics_listening_duration,
                                statisticDurationLabel(listeningSeconds)
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            if (expanded) {
                when (detail?.status) {
                    null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    ReadingDayDetailStatus.UNSUPPORTED -> Text(stringResource(R.string.secondary_statistics_day_detail_unavailable))
                    ReadingDayDetailStatus.ERROR -> Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.secondary_statistics_day_detail_error))
                        Button(onClick = { retryKey++ }) {
                            Text(stringResource(R.string.secondary_try_again))
                        }
                    }
                    ReadingDayDetailStatus.AVAILABLE -> {
                        val loaded = detail
                        if (loaded == null || loaded.sessions.isEmpty()) {
                            Text(stringResource(R.string.secondary_statistics_day_detail_empty))
                        } else {
                            loaded.sessions.forEach { session ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        session.bookTitle ?: stringResource(R.string.secondary_statistics_unknown_book),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        stringResource(
                                            if (session.medium.equals("listening", ignoreCase = true)) {
                                                R.string.secondary_statistics_session_listening
                                            } else {
                                                R.string.secondary_statistics_session_reading
                                            },
                                            session.format ?: stringResource(R.string.secondary_statistics_unknown_format)
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        stringResource(
                                            R.string.secondary_statistics_session_time,
                                            session.startedAt,
                                            session.endedAt
                                        ),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        stringResource(
                                            R.string.secondary_statistics_session_duration,
                                            statisticDurationLabel(session.secondsOnDay)
                                        ),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        stringResource(
                                            R.string.secondary_statistics_session_device,
                                            session.device
                                        ),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    session.progressDelta?.let { delta ->
                                        Text(
                                            stringResource(R.string.secondary_statistics_session_progress, formatReadingProgressDelta(delta)),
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

@Composable
private fun StatisticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}

@Composable
private fun StatisticsCenteredState(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        content = content
    )
}

@Composable
private fun statisticDurationLabel(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    return if (hours > 0) {
        stringResource(R.string.secondary_statistics_duration_hours, hours, minutes)
    } else {
        stringResource(R.string.secondary_statistics_duration_minutes, minutes)
    }
}

private fun formatStatisticPercent(value: Double): String =
    "${String.format(Locale.US, "%.1f", value.coerceIn(0.0, 100.0))}%"

private fun formatReadingProgressDelta(value: Double): String =
    "${String.format(Locale.US, "%+.1f", value)}%"
