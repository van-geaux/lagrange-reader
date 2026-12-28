package com.vangeaux.lagrange

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StatisticsDailyCardInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun expandingAnotherDayClosesTheFirstAndLoadsOnlySelectedDays() {
        val requestedDays = mutableStateListOf<String>()
        composeRule.setContent {
            MaterialTheme {
                StatisticsScreen(
                    loader = { statisticsForDays },
                    dayDetailLoader = { day ->
                        requestedDays += day
                        availableDetail(day, "Book for $day")
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        val firstDay = dayCardTag(firstDayKey)
        val secondDay = dayCardTag(secondDayKey)
        waitForCard(firstDay)
        composeRule.onNodeWithTag(firstDay).performScrollTo().performClick()
        composeRule.onNodeWithText("Book for $firstDayKey").assertIsDisplayed()
        assertCardAnchoredToViewportInset(firstDay)
        assertEquals(listOf(firstDayKey), requestedDays.toList())

        composeRule.onNodeWithTag(secondDay).performScrollTo().performClick()
        composeRule.onNodeWithText("Book for $secondDayKey").assertIsDisplayed()
        assertCardAnchoredToViewportInset(secondDay)
        composeRule.onAllNodesWithText("Book for $firstDayKey").assertCountEquals(0)
        assertEquals(listOf(firstDayKey, secondDayKey), requestedDays.toList())
        val expectedTop = with(composeRule.density) { 16.dp.toPx() }
        composeRule.onNodeWithTag("statistics_list").performTouchInput { swipeUp() }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onNodeWithTag(secondDay).fetchSemanticsNode().boundsInRoot.top < expectedTop - 5f
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag(secondDay).performScrollTo().performClick()
        composeRule.onAllNodesWithText("Book for $secondDayKey").assertCountEquals(0)
        assertEquals(listOf(firstDayKey, secondDayKey), requestedDays.toList())
    }

    @Test
    fun failedDailyDetailCanBeRetriedWithoutClosingItsCard() {
        val requests = AtomicInteger()
        composeRule.setContent {
            MaterialTheme {
                StatisticsScreen(
                    loader = { statisticsForDays.copy(dailyReading = listOf(statisticsForDays.dailyReading.first())) },
                    dayDetailLoader = { day ->
                        if (requests.incrementAndGet() == 1) {
                            UserReadingDayDetail(day, null, 0L, 0L, emptyList(), ReadingDayDetailStatus.ERROR)
                        } else {
                            availableDetail(day, "Recovered title")
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        val firstDay = dayCardTag(firstDayKey)
        waitForCard(firstDay)
        composeRule.onNodeWithTag(firstDay).performScrollTo().performClick()
        composeRule.onNodeWithText("Couldn't load session details.").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").performClick()
        composeRule.onNodeWithText("Recovered title").assertIsDisplayed()
        assertEquals(2, requests.get())
    }

    private fun assertCardAnchoredToViewportInset(tag: String) {
        val expectedTop = with(composeRule.density) { 16.dp.toPx() }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            runCatching {
                abs(composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top - expectedTop) <= 2f
            }.getOrDefault(false)
        }
    }

    private fun waitForCard(tag: String) {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun dayCardTag(day: String) = "statistics_day_$day"

    private fun availableDetail(day: String, title: String) = UserReadingDayDetail(
        day = day,
        timezone = "UTC",
        readingSeconds = 60L,
        listeningSeconds = 0L,
        sessions = listOf(
            UserReadingSessionDetail(
                id = 1L,
                bookId = 2L,
                bookTitle = title,
                hasCover = false,
                coverVersion = null,
                format = "EPUB",
                medium = "reading",
                device = "phone",
                startedAt = "2026-12-26T10:00:00Z",
                endedAt = "2026-12-26T10:01:00Z",
                secondsOnDay = 60L,
                progressDelta = null
            )
        )
    )

    private companion object {
        const val firstDayKey = "2026-12-26"
        const val secondDayKey = "2026-12-25"
        val statisticsForDays = UserStatistics(
            dailyReading = (0..7).map { offset ->
                UserDailyReadingStat(
                    day = "2026-12-${26 - offset}",
                    readingSeconds = 60L + offset,
                    sessionsCount = 1
                )
            }
        )
    }
}
