package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookRatingInteractionTest {
    @Test
    fun halfStarProviderCyclesTappedStarHalfFullThenClear() {
        assertEquals(3.5, nextBookRatingForStar(current = null, star = 4, supportsHalfStars = true)!!, 0.0)
        assertEquals(4.0, nextBookRatingForStar(current = 3.5, star = 4, supportsHalfStars = true)!!, 0.0)
        assertNull(nextBookRatingForStar(current = 4.0, star = 4, supportsHalfStars = true))
    }

    @Test
    fun tappingDifferentStarStartsThatStarCycle() {
        assertEquals(2.5, nextBookRatingForStar(current = 4.0, star = 3, supportsHalfStars = true)!!, 0.0)
    }

    @Test
    fun fullStarProviderCyclesFullThenClear() {
        assertEquals(4.0, nextBookRatingForStar(current = null, star = 4, supportsHalfStars = false)!!, 0.0)
        assertNull(nextBookRatingForStar(current = 4.0, star = 4, supportsHalfStars = false))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsStarOutsideFiveStarScale() {
        nextBookRatingForStar(current = null, star = 6, supportsHalfStars = true)
    }
}
