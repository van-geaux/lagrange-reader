package com.vangeaux.lagrange.provider.opds

import com.vangeaux.lagrange.core.ProviderFeatureAvailability

@Suppress("UNUSED_PARAMETER")
internal fun opdsFeatureAvailability(legacyCwa: Boolean): ProviderFeatureAvailability =
    ProviderFeatureAvailability(
        serverHostedSignIn = false,
        libraryBookCatalog = true,
        seriesCatalog = false,
        annotations = false,
        achievements = false,
        statistics = false,
        smartScopes = false,
        collections = false,
        authors = false,
        userRating = false,
        extendedReadingStatuses = false,
        readingStatusOptions = emptyList(),
        libraryRecommendations = legacyCwa,
        libraryCatalogNavigation = !legacyCwa
    )
