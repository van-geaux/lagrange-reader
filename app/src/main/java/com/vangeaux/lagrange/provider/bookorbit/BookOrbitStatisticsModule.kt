package com.vangeaux.lagrange.provider.bookorbit

import com.vangeaux.lagrange.BookOrbitPayloadParser
import com.vangeaux.lagrange.HttpRequestException
import com.vangeaux.lagrange.UserDailyReadingStat
import com.vangeaux.lagrange.UserReadingYearStats
import com.vangeaux.lagrange.UserStatistics
import com.vangeaux.lagrange.UserStatisticsStatus
import com.vangeaux.lagrange.core.StatisticsModule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Provider-owned adapter for legacy and current BookOrbit statistics routes. */

internal class BookOrbitStatisticsModule(
    private val requestExecutor: BookOrbitAuthenticatedJsonRequestExecutor?
) : StatisticsModule {
    override suspend fun loadUserStatistics(): UserStatistics = withContext(Dispatchers.IO) {
        val executor = requestExecutor ?: return@withContext UserStatistics(status = UserStatisticsStatus.ERROR)
        try {
            val summary = BookOrbitPayloadParser.parseUserStatisticsSummary(
                executor.executeAuthenticatedJsonRequest(SUMMARY_PATH, "GET", null)
            )
            val dailyReadingPayload = try {
                executor.executeAuthenticatedJsonRequest(LEGACY_DAILY_READING_PATH, "GET", null)
            } catch (error: HttpRequestException) {
                if (error.code != 404) throw error
                null
            }
            if (dailyReadingPayload != null) {
                UserStatistics(
                    summary = summary,
                    dailyReading = BookOrbitPayloadParser.parseUserDailyReading(dailyReadingPayload)
                )
            } else {
                val (readingYearPayload, readingCalendarPayload) = coroutineScope {
                    val readingYear = async {
                        executor.executeAuthenticatedJsonRequest(READING_YEAR_PATH, "GET", null)
                    }
                    val readingCalendar = async {
                        executor.executeAuthenticatedJsonRequest(READING_CALENDAR_PATH, "GET", null)
                    }
                    readingYear.await() to readingCalendar.await()
                }
                UserStatistics(
                    summary = summary,
                    dailyReading = parseReadingCalendar(readingCalendarPayload),
                    readingYear = parseReadingYear(readingYearPayload)
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: HttpRequestException) {
            UserStatistics(
                status = if (error.code == 404) UserStatisticsStatus.UNSUPPORTED else UserStatisticsStatus.ERROR
            )
        } catch (_: Exception) {
            UserStatistics(status = UserStatisticsStatus.ERROR)
        }
    }

    private fun parseReadingYear(payload: String): UserReadingYearStats {
        val root = JSONObject(payload)
        return UserReadingYearStats(
            totalSeconds = root.optLong("totalSeconds").coerceAtLeast(0L),
            previousTotalSeconds = root.optLong("previousTotalSeconds").coerceAtLeast(0L),
            finishedCount = root.optInt("finishedCount").coerceAtLeast(0),
            goalBooks = root.nullableInt("goalBooks")?.coerceAtLeast(0),
            goalReachedOn = root.nullableString("goalReachedOn"),
            currentStreak = root.optInt("currentStreak").coerceAtLeast(0),
            longestStreak = root.optInt("longestStreak").coerceAtLeast(0),
            daysRead = root.optInt("daysRead").coerceAtLeast(0)
        )
    }

    private fun parseReadingCalendar(payload: String): List<UserDailyReadingStat> {
        val days = JSONObject(payload).optJSONArray("days") ?: JSONArray()
        return buildList {
            for (index in 0 until days.length()) {
                val day = days.optJSONObject(index) ?: continue
                val date = day.nullableString("day") ?: continue
                add(
                    UserDailyReadingStat(
                        day = date,
                        readingSeconds = day.optLong("readingSeconds").coerceAtLeast(0L),
                        listeningSeconds = day.optLong("listeningSeconds").coerceAtLeast(0L),
                        sessionsCount = day.optInt("sessionsCount").coerceAtLeast(0)
                    )
                )
            }
        }
    }

    private fun JSONObject.nullableInt(name: String): Int? =
        if (!has(name) || isNull(name)) null else optInt(name)

    private fun JSONObject.nullableString(name: String): String? =
        if (!has(name) || isNull(name)) null else optString(name).takeIf(String::isNotBlank)

    private companion object {
        const val SUMMARY_PATH = "/api/v1/user-statistics/summary"
        const val LEGACY_DAILY_READING_PATH = "/api/v1/user-statistics/daily-reading?days=30"
        const val READING_YEAR_PATH = "/api/v1/user-statistics/reading-year?period=last-12-months"
        const val READING_CALENDAR_PATH = "/api/v1/user-statistics/reading-calendar?period=last-12-months"
    }
}
