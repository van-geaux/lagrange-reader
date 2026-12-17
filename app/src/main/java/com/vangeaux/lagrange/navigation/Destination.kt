package com.vangeaux.lagrange.navigation

import com.vangeaux.lagrange.BookCollectionKind
import com.vangeaux.lagrange.HomeSection
import com.vangeaux.lagrange.OptionsCategory

/**
 * How a destination participates in navigation.
 *
 * [MODAL] describes overlay semantics and lifecycle only. It does not imply dialog chrome
 * or a distinct visual style; modal destinations still look and behave like ordinary pages.
 */
internal enum class PresentationKind {
    PRIMARY,
    PAGE,
    MODAL,
    FLOW
}

internal enum class PrimaryRoot {
    HOME,
    LIBRARIES,
    SEARCH,
    ME
}

/** Entity modal kinds that may participate in breadcrumb nesting. */
internal enum class ModalKind {
    BOOK_DETAIL,
    SERIES_DETAIL,
    AUTHOR_DETAIL,
    COLLECTION_DETAIL
}

/**
 * A destination encodes object identity only. It never stores the entry path, breadcrumb
 * position, or presentation data; mutable content belongs to the corresponding NavEntry.
 */
internal interface AppDestination

internal data object HomeDestination : AppDestination

internal data object LibrariesDestination : AppDestination

internal data object SearchDestination : AppDestination

internal data object MeDestination : AppDestination

internal data class DownloadsDestination(
    val libraryId: String? = null
) : AppDestination

internal data object CollectionsDestination : AppDestination

internal data class CollectionDetailDestination(
    val collectionKind: BookCollectionKind,
    val collectionId: String
) : AppDestination

internal data class SeriesCatalogDestination(
    val persistenceKey: String,
    val libraryId: String? = null
) : AppDestination

internal data class SeriesGenreListDestination(
    val genre: String
) : AppDestination

internal data class SeriesDetailDestination(
    val seriesKey: String
) : AppDestination

internal data object AuthorsCatalogDestination : AppDestination

internal data class AuthorDetailDestination(
    val authorId: String
) : AppDestination

internal data object AnnotationsDestination : AppDestination

internal data object StatisticsDestination : AppDestination

internal data object AchievementsDestination : AppDestination

internal data object OptionsDestination : AppDestination

internal data class SettingsCategoryDestination(
    val category: OptionsCategory
) : AppDestination

internal data class SettingsSubpageDestination(
    val category: OptionsCategory,
    val subDestination: String
) : AppDestination

internal data object AboutDestination : AppDestination

internal data class HomeSectionDestination(
    val section: HomeSection,
    val libraryId: String? = null
) : AppDestination

internal data class GenreBooksDestination(
    val genre: String
) : AppDestination

internal data class LibraryCatalogDestination(
    val targetId: String
) : AppDestination

internal data class BookDetailDestination(
    val libraryId: String,
    val bookId: String,
    val fileId: String? = null
) : AppDestination

internal fun PrimaryRoot.destination(): AppDestination = when (this) {
    PrimaryRoot.HOME -> HomeDestination
    PrimaryRoot.LIBRARIES -> LibrariesDestination
    PrimaryRoot.SEARCH -> SearchDestination
    PrimaryRoot.ME -> MeDestination
}

internal fun AppDestination.primaryRootOrNull(): PrimaryRoot? = when (this) {
    HomeDestination -> PrimaryRoot.HOME
    LibrariesDestination -> PrimaryRoot.LIBRARIES
    SearchDestination -> PrimaryRoot.SEARCH
    MeDestination -> PrimaryRoot.ME
    else -> null
}
