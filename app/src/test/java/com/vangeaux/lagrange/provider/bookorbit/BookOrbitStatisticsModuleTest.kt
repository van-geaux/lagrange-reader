package com.vangeaux.lagrange.provider.bookorbit

import com.vangeaux.lagrange.HttpRequestException
import com.vangeaux.lagrange.UserStatisticsStatus
import kotlinx.coroutines.runBlocking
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
        val paths = mutableListOf<String>()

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
