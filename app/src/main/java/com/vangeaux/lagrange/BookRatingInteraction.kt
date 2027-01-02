package com.vangeaux.lagrange

/** Returns the next value selected by tapping one of the five visible stars. */
internal fun nextBookRatingForStar(
    current: Double?,
    star: Int,
    supportsHalfStars: Boolean
): Double? {
    require(star in 1..5) { "Star must be between 1 and 5" }
    val half = star - 0.5
    val full = star.toDouble()
    return if (supportsHalfStars) {
        when (current) {
            half -> full
            full -> null
            else -> half
        }
    } else {
        if (current == full) null else full
    }
}
