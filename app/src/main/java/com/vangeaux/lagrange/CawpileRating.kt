package com.vangeaux.lagrange

import kotlin.math.roundToInt

enum class CawpileVariant(val wireValue: String) {
    FICTION("fiction"),
    NONFICTION("nonfiction");

    companion object {
        fun fromWireValue(value: String?): CawpileVariant? = entries.firstOrNull { it.wireValue == value }
    }
}

data class CawpileScores(
    val c: Int,
    val a: Int,
    val w: Int,
    val p: Int,
    val i: Int,
    val l: Int,
    val e: Int
) {
    init {
        require(listOf(c, a, w, p, i, l, e).all { it in 1..10 }) {
            "CAWPILE scores must be whole numbers from 1 through 10."
        }
    }

    fun asWireMap(): Map<String, Int> = mapOf(
        "c" to c,
        "a" to a,
        "w" to w,
        "p" to p,
        "i" to i,
        "l" to l,
        "e" to e
    )
}

data class CawpileRatingAvailability(
    val enabled: Boolean = false,
    val supportsHalfStarConversion: Boolean = false
)

data class CawpileRating(
    val variant: CawpileVariant,
    val scores: CawpileScores
) {
    val score: Double
        get() = ((scores.asWireMap().values.sum() * 10.0 / 7.0).roundToInt() / 10.0)

    val derivedStars: Double
        get() = derivedStars(supportsHalfStarConversion = true)

    fun derivedStars(supportsHalfStarConversion: Boolean): Double = if (supportsHalfStarConversion) {
        score.roundToInt().coerceIn(1, 10) / 2.0
    } else {
        when {
            score >= 9.0 -> 5.0
            score >= 7.0 -> 4.0
            score >= 4.6 -> 3.0
            score >= 2.3 -> 2.0
            else -> 1.0
        }
    }
}