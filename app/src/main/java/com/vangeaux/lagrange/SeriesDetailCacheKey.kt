package com.vangeaux.lagrange

internal data class SeriesDetailCacheKey(
    val seriesKey: String,
    val libraryId: String? = null
)

/** Provides a stable identity for series-detail loads within their library scope. */
internal fun seriesDetailCacheKey(seriesKey: String?, libraryId: String?): SeriesDetailCacheKey? =
    seriesKey?.let { SeriesDetailCacheKey(seriesKey = it, libraryId = libraryId) }
