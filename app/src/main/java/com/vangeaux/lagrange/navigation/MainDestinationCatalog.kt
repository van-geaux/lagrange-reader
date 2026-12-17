package com.vangeaux.lagrange.navigation

/** Main App destination sitemap and modal nesting policy. */
internal object MainDestinationCatalog {
    val sitemap = DestinationSitemap(
        listOf(
            registerDestination<HomeDestination>(
                key = "home",
                kind = PresentationKind.PRIMARY,
                titleKey = { "home" }
            ),
            registerDestination<LibrariesDestination>(
                key = "libraries",
                kind = PresentationKind.PRIMARY,
                titleKey = { "library" }
            ),
            registerDestination<SearchDestination>(
                key = "search",
                kind = PresentationKind.PRIMARY,
                titleKey = { "search" }
            ),
            registerDestination<MeDestination>(
                key = "me",
                kind = PresentationKind.PRIMARY,
                titleKey = { "me" }
            ),
            registerDestination<DownloadsDestination>(
                key = "downloads",
                kind = PresentationKind.PAGE,
                titleKey = { "downloads" }
            ),
            registerDestination<CollectionsDestination>(
                key = "collections",
                kind = PresentationKind.PAGE,
                attributeKey = "collection",
                titleKey = { "collections" }
            ),
            registerDestination<CollectionDetailDestination>(
                key = "collection_detail",
                kind = PresentationKind.MODAL,
                modalKind = ModalKind.COLLECTION_DETAIL,
                modalTagKey = "collection",
                titleKey = { "collection_detail" }
            ),
            registerDestination<SeriesCatalogDestination>(
                key = "series_catalog",
                kind = PresentationKind.PAGE,
                attributeKey = "series",
                titleKey = { "series" }
            ),
            registerDestination<SeriesGenreListDestination>(
                key = "series_genre_list",
                kind = PresentationKind.PAGE,
                titleKey = { "series_genre" }
            ),
            registerDestination<SeriesDetailDestination>(
                key = "series_detail",
                kind = PresentationKind.MODAL,
                modalKind = ModalKind.SERIES_DETAIL,
                modalTagKey = "series",
                titleKey = { "series" }
            ),
            registerDestination<AuthorsCatalogDestination>(
                key = "authors_catalog",
                kind = PresentationKind.PAGE,
                attributeKey = "author",
                titleKey = { "authors" }
            ),
            registerDestination<AuthorDetailDestination>(
                key = "author_detail",
                kind = PresentationKind.MODAL,
                modalKind = ModalKind.AUTHOR_DETAIL,
                modalTagKey = "author",
                titleKey = { "author" }
            ),
            registerDestination<AnnotationsDestination>(
                key = "annotations",
                kind = PresentationKind.PAGE,
                titleKey = { "annotations" }
            ),
            registerDestination<StatisticsDestination>(
                key = "statistics",
                kind = PresentationKind.PAGE,
                titleKey = { "statistics" }
            ),
            registerDestination<AchievementsDestination>(
                key = "achievements",
                kind = PresentationKind.PAGE,
                titleKey = { "achievements" }
            ),
            registerDestination<OptionsDestination>(
                key = "options",
                kind = PresentationKind.PAGE,
                titleKey = { "options" }
            ),
            registerDestination<SettingsCategoryDestination>(
                key = "settings_category",
                kind = PresentationKind.PAGE,
                titleKey = { "settings_category" }
            ),
            registerDestination<SettingsSubpageDestination>(
                key = "settings_subpage",
                kind = PresentationKind.PAGE,
                titleKey = { "settings_subpage" }
            ),
            registerDestination<AboutDestination>(
                key = "about",
                kind = PresentationKind.PAGE,
                titleKey = { "about" }
            ),
            registerDestination<HomeSectionDestination>(
                key = "home_section",
                kind = PresentationKind.PAGE,
                titleKey = { "home_section" }
            ),
            registerDestination<GenreBooksDestination>(
                key = "genre_books",
                kind = PresentationKind.PAGE,
                titleKey = { "genre_books" }
            ),
            registerDestination<LibraryCatalogDestination>(
                key = "library_catalog",
                kind = PresentationKind.PAGE,
                titleKey = { "library_catalog" }
            ),
            registerDestination<BookDetailDestination>(
                key = "book_detail",
                kind = PresentationKind.MODAL,
                modalKind = ModalKind.BOOK_DETAIL,
                modalTagKey = "book_details",
                titleKey = { "book_details" }
            )
        )
    )

    val modalRelations = ModalRelationTable(
        mapOf(
            ModalKind.AUTHOR_DETAIL to setOf(
                ModalKind.SERIES_DETAIL,
                ModalKind.BOOK_DETAIL
            ),
            ModalKind.SERIES_DETAIL to setOf(
                ModalKind.BOOK_DETAIL
            ),
            ModalKind.COLLECTION_DETAIL to setOf(
                ModalKind.SERIES_DETAIL,
                ModalKind.BOOK_DETAIL
            )
        )
    )

    fun validationErrors(): List<String> =
        sitemap.validate() + modalRelations.validate(sitemap)
}
