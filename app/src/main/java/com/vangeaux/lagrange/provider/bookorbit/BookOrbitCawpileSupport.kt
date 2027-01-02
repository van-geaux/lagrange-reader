package com.vangeaux.lagrange.provider.bookorbit

import com.vangeaux.lagrange.BookDetailInfo
import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.CawpileRating
import com.vangeaux.lagrange.CawpileRatingAvailability

/** BookOrbit-only transport and account feature support for CAWPILE ratings. */
interface BookOrbitCawpileSupport {
    suspend fun getCawpileRatingAvailability(): CawpileRatingAvailability
    suspend fun setBookCawpile(book: BookSummary, rating: CawpileRating): BookDetailInfo
    suspend fun clearBookCawpile(book: BookSummary): BookDetailInfo
}