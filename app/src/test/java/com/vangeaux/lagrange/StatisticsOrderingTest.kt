package com.vangeaux.lagrange

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class StatisticsOrderingTest {
    @Test
    fun `daily reading is newest first and limited to the newest thirty days`() {
        val ascendingDays = (0 until 35).map { offset ->
            val day = LocalDate.of(2026, 1, 1).plusDays(offset.toLong()).toString()
            UserDailyReadingStat(day = day)
        }

        val result = recentDailyReadingDescending(ascendingDays)

        assertEquals(30, result.size)
        assertEquals("2026-02-04", result.first().day)
        assertEquals("2026-01-06", result.last().day)
        assertEquals(
            (34 downTo 5).map { LocalDate.of(2026, 1, 1).plusDays(it.toLong()).toString() },
            result.map { it.day }
        )
    }
}
