package com.vangeaux.lagrange.provider.bookorbit

import com.vangeaux.lagrange.HttpRequestException
import com.vangeaux.lagrange.ReadingDayDetailStatus
import com.vangeaux.lagrange.UserStatisticsStatus
import kotlinx.coroutines.runBlocking
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookOrbitStatisticsModuleTest {
    @Test
    fun `legacy server summary and daily reading remain supported`() = runBlocking {
        val transport = RecordingStatisticsTransport { path ->
            when (path) {
                "/api/v1/user-statistics/summary" -> summaryPayload
                "/api/v1/user-statistics/daily-reading?days=30" ->
                    """[{"day":"2026-12-26","readingSeconds":3600,"progressDelta":2.5,"eventsCount":4}]"""
                else -> error("Unexpected route: $path")
            }
        }

        val result = BookOrbitStatisticsModule(transport).loadUserStatistics()

        assertEquals(UserStatisticsStatus.AVAILABLE, result.status)
        assertEquals(12, result.summary?.trackedBooks)
        assertNull(result.readingYear)
        assertEquals("2026-12-26", result.dailyReading.single().day)
        assertEquals(3600L, result.dailyReading.single().readingSeconds)
        assertEquals(4, result.dailyReading.single().eventsCount)
        assertNull(result.dailyReading.single().sessionsCount)
        assertEquals(
            listOf(
                "/api/v1/user-statistics/summary",
                "/api/v1/user-statistics/daily-reading?days=30"
            ),
            transport.paths
        )
    }

    @Test
    fun `new server falls back to reading year and calendar after legacy route 404`() = runBlocking {
        val transport = RecordingStatisticsTransport { path ->
            when (path) {
                "/api/v1/user-statistics/summary" -> summaryPayload
                "/api/v1/user-statistics/daily-reading?days=30" -> throw HttpRequestException(404, "load daily reading")
                "/api/v1/user-statistics/reading-year?period=last-12-months" -> readingYearPayload
                "/api/v1/user-statistics/reading-calendar?period=last-12-months" -> readingCalendarPayload
                else -> error("Unexpected route: $path")
            }
        }

        val result = BookOrbitStatisticsModule(transport).loadUserStatistics()

        assertEquals(UserStatisticsStatus.AVAILABLE, result.status)
        assertEquals(12, result.summary?.trackedBooks)
        assertEquals(7200L, result.readingYear?.totalSeconds)
        assertEquals(3, result.readingYear?.finishedCount)
        assertEquals(5, result.readingYear?.daysRead)
        assertEquals(2, result.readingYear?.currentStreak)
        assertEquals("2026-12-26", result.dailyReading.single().day)
        assertEquals(3600L, result.dailyReading.single().readingSeconds)
        assertEquals(1800L, result.dailyReading.single().listeningSeconds)
        assertEquals(3, result.dailyReading.single().sessionsCount)
        assertNull(result.dailyReading.single().progressDelta)
        assertEquals(4, transport.paths.size)
        assertEquals(
            setOf(
                "/api/v1/user-statistics/summary",
                "/api/v1/user-statistics/daily-reading?days=30",
                "/api/v1/user-statistics/reading-year?period=last-12-months",
                "/api/v1/user-statistics/reading-calendar?period=last-12-months"
            ),
            transport.paths.toSet()
        )
    }

    @Test
    fun `non-404 failure stays retryable and does not try newer routes`() = runBlocking {
        val transport = RecordingStatisticsTransport { path ->
            when (path) {
                "/api/v1/user-statistics/summary" -> summaryPayload
                "/api/v1/user-statistics/daily-reading?days=30" -> throw HttpRequestException(503, "load daily reading")
                else -> error("Unexpected route: $path")
            }
        }

        val result = BookOrbitStatisticsModule(transport).loadUserStatistics()

        assertEquals(UserStatisticsStatus.ERROR, result.status)
        assertTrue(result.dailyReading.isEmpty())
        assertEquals(
            listOf(
                "/api/v1/user-statistics/summary",
                "/api/v1/user-statistics/daily-reading?days=30"
            ),
            transport.paths
        )
    }

    @Test
    fun `reading day returns detailed sessions from the current endpoint`() = runBlocking {
        val transport = RecordingStatisticsTransport { path ->
            assertEquals("/api/v1/user-statistics/reading-day/2026-12-26", path)
            """{"day":"2026-12-26","timezone":"Asia/Jakarta","readingSeconds":1200,"listeningSeconds":600,"sessionsCount":2,"sessions":[{"id":9,"bookId":41,"bookTitle":"Example title","hasCover":true,"coverVersion":3,"format":"EPUB","medium":"reading","device":"phone","startedAt":"2026-12-26T10:00:00.000Z","endedAt":"2026-12-26T10:20:00.000Z","secondsOnDay":1200,"progressDelta":1.5},{"id":10,"bookId":42,"bookTitle":null,"hasCover":false,"coverVersion":null,"format":null,"medium":"listening","device":"unknown","startedAt":"2026-12-26T11:00:00.000Z","endedAt":"2026-12-26T11:10:00.000Z","secondsOnDay":600,"progressDelta":null}]}"""
        }

        val result = BookOrbitStatisticsModule(transport).loadReadingDay("2026-12-26")

        assertEquals(ReadingDayDetailStatus.AVAILABLE, result.status)
        assertEquals("Asia/Jakarta", result.timezone)
        assertEquals(2, result.sessions.size)
        assertEquals("Example title", result.sessions.first().bookTitle)
        assertEquals(41L, result.sessions.first().bookId)
        assertEquals(1200L, result.sessions.first().secondsOnDay)
        assertEquals(1.5, result.sessions.first().progressDelta!!, 0.001)
        assertNull(result.sessions.last().bookTitle)
        assertNull(result.sessions.last().progressDelta)
        assertEquals(listOf("/api/v1/user-statistics/reading-day/2026-12-26"), transport.paths)
    }

    @Test
    fun `reading day maps missing route to unavailable and server failure to retryable`() = runBlocking {
        val missing = BookOrbitStatisticsModule(RecordingStatisticsTransport {
            throw HttpRequestException(404, "load reading day")
        }).loadReadingDay("2026-12-26")
        val failed = BookOrbitStatisticsModule(RecordingStatisticsTransport {
            throw HttpRequestException(503, "load reading day")
        }).loadReadingDay("2026-12-26")

        assertEquals(ReadingDayDetailStatus.UNSUPPORTED, missing.status)
        assertEquals(ReadingDayDetailStatus.ERROR, failed.status)
    }

    @Test
    fun `missing summary remains unsupported`() = runBlocking {
        val transport = RecordingStatisticsTransport { path ->
            if (path == "/api/v1/user-statistics/summary") {
                throw HttpRequestException(404, "load summary")
            }
            error("Unexpected route after unsupported summary: $path")
        }

        val result = BookOrbitStatisticsModule(transport).loadUserStatistics()

        assertEquals(UserStatisticsStatus.UNSUPPORTED, result.status)
        assertNull(result.summary)
        assertNull(result.readingYear)
        assertTrue(result.dailyReading.isEmpty())
        assertEquals(listOf("/api/v1/user-statistics/summary"), transport.paths)
    }

    private class RecordingStatisticsTransport(
        private val response: (String) -> String
    ) : BookOrbitAuthenticatedJsonRequestExecutor {
        val paths = CopyOnWriteArrayList<String>()

        override suspend fun executeAuthenticatedJsonRequest(path: String, method: String, jsonBody: String?): String {
            assertEquals("GET", method)
            assertNull(jsonBody)
            paths += path
            return response(path)
        }
    }

    private companion object {
        const val summaryPayload = """{"trackedBooks":12,"startedBooks":8,"inProgressBooks":3,"completedBooks":5,"meanProgressPercent":42.5}"""
        const val readingYearPayload = """{"period":{"key":"last-12-months","startDay":"2025-12-27","endDay":"2026-12-27","today":"2026-12-27","previousStartDay":"2024-12-27","previousEndDay":"2025-12-26","timezone":"UTC"},"availableYears":[2026,2025],"totalSeconds":7200,"previousTotalSeconds":5000,"finishedCount":3,"goalBooks":12,"goalReachedOn":null,"currentStreak":2,"longestStreak":8,"longestStreakEnd":"2026-11-10","daysRead":5,"daysElapsed":365}"""
        const val readingCalendarPayload = """{"period":{"key":"last-12-months","startDay":"2025-12-27","endDay":"2026-12-27","today":"2026-12-27","previousStartDay":"2024-12-27","previousEndDay":"2025-12-26","timezone":"UTC"},"days":[{"day":"2026-12-26","readingSeconds":3600,"listeningSeconds":1800,"sessionsCount":3}],"parts":[]}"""
    }
}
