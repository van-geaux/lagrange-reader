package com.vangeaux.lagrange.navigation

import com.vangeaux.lagrange.BookCollectionKind
import com.vangeaux.lagrange.HomeSection
import com.vangeaux.lagrange.OptionsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationSitemapTest {
    @Test
    fun `main catalog is complete and valid`() {
        assertEquals(emptyList<String>(), MainDestinationCatalog.validationErrors())
    }

    @Test
    fun `main sitemap registers every app destination`() {
        val expected = setOf(
            HomeDestination::class,
            LibrariesDestination::class,
            SearchDestination::class,
            MeDestination::class,
            DownloadsDestination::class,
            CollectionsDestination::class,
            CollectionDetailDestination::class,
            SeriesCatalogDestination::class,
            SeriesGenreListDestination::class,
            SeriesDetailDestination::class,
            AuthorsCatalogDestination::class,
            AuthorDetailDestination::class,
            AnnotationsDestination::class,
            StatisticsDestination::class,
            AchievementsDestination::class,
            OptionsDestination::class,
            SettingsCategoryDestination::class,
            SettingsSubpageDestination::class,
            AboutDestination::class,
            HomeSectionDestination::class,
            GenreBooksDestination::class,
            LibraryCatalogDestination::class,
            BookDetailDestination::class
        )

        assertEquals(expected, MainDestinationCatalog.sitemap.registeredDestinationTypes)
    }

    @Test
    fun `destinations expose the agreed presentation kinds`() {
        val sitemap = MainDestinationCatalog.sitemap

        assertEquals(
            PresentationKind.PRIMARY,
            sitemap.specFor(HomeDestination).kind
        )
        assertEquals(
            PresentationKind.PRIMARY,
            sitemap.specFor(LibrariesDestination).kind
        )
        assertEquals(
            PresentationKind.PRIMARY,
            sitemap.specFor(SearchDestination).kind
        )
        assertEquals(
            PresentationKind.PRIMARY,
            sitemap.specFor(MeDestination).kind
        )
        assertEquals(
            PresentationKind.PAGE,
            sitemap.specFor(CollectionsDestination).kind
        )
        assertEquals(
            PresentationKind.PAGE,
            sitemap.specFor(HomeSectionDestination(HomeSection.ON_DECK)).kind
        )
        assertEquals(
            PresentationKind.MODAL,
            sitemap.specFor(
                CollectionDetailDestination(BookCollectionKind.COLLECTION, "favorites")
            ).kind
        )
        assertEquals(
            PresentationKind.MODAL,
            sitemap.specFor(BookDetailDestination("lib-1", "book-1", "file-1")).kind
        )
        assertEquals(
            PresentationKind.MODAL,
            sitemap.specFor(SeriesDetailDestination("series-1")).kind
        )
        assertEquals(
            PresentationKind.MODAL,
            sitemap.specFor(AuthorDetailDestination("author-1")).kind
        )
    }

    @Test
    fun `modal specs carry their semantic kind and breadcrumb tag`() {
        val sitemap = MainDestinationCatalog.sitemap

        val book = sitemap.specFor(BookDetailDestination("lib-1", "book-1"))
        assertEquals(ModalKind.BOOK_DETAIL, book.modalKind)
        assertEquals("book_details", book.modalTagKey)

        val series = sitemap.specFor(SeriesDetailDestination("series-1"))
        assertEquals(ModalKind.SERIES_DETAIL, series.modalKind)
        assertEquals("series", series.modalTagKey)

        val author = sitemap.specFor(AuthorDetailDestination("author-1"))
        assertEquals(ModalKind.AUTHOR_DETAIL, author.modalKind)
        assertEquals("author", author.modalTagKey)

        val collection = sitemap.specFor(
            CollectionDetailDestination(BookCollectionKind.COLLECTION, "favorites")
        )
        assertEquals(ModalKind.COLLECTION_DETAIL, collection.modalKind)
        assertEquals("collection", collection.modalTagKey)
    }

    @Test
    fun `modal relation table allows nested entity chains and rejects reverse edges`() {
        val relations = MainDestinationCatalog.modalRelations

        assertTrue(relations.canNest(ModalKind.AUTHOR_DETAIL, ModalKind.SERIES_DETAIL))
        assertTrue(relations.canNest(ModalKind.AUTHOR_DETAIL, ModalKind.BOOK_DETAIL))
        assertTrue(relations.canNest(ModalKind.SERIES_DETAIL, ModalKind.BOOK_DETAIL))
        assertTrue(
            relations.canNest(ModalKind.COLLECTION_DETAIL, ModalKind.SERIES_DETAIL)
        )
        assertTrue(relations.canNest(ModalKind.COLLECTION_DETAIL, ModalKind.BOOK_DETAIL))

        assertFalse(relations.canNest(ModalKind.BOOK_DETAIL, ModalKind.SERIES_DETAIL))
        assertFalse(relations.canNest(ModalKind.BOOK_DETAIL, ModalKind.AUTHOR_DETAIL))
        assertFalse(relations.canNest(ModalKind.SERIES_DETAIL, ModalKind.AUTHOR_DETAIL))
        assertFalse(relations.canNest(ModalKind.AUTHOR_DETAIL, ModalKind.AUTHOR_DETAIL))
    }

    @Test
    fun `unknown destinations use a safe page spec and report the miss`() {
        var missing: AppDestination? = null

        val spec = MainDestinationCatalog.sitemap.specFor(UnregisteredDestination) {
            missing = it
        }

        assertSame(UnregisteredDestination, missing)
        assertEquals("unknown", spec.key)
        assertEquals(PresentationKind.PAGE, spec.kind)
        assertEquals(null, spec.modalKind)
        assertEquals("unknown", spec.titleKeyFor(UnregisteredDestination))
    }

    @Test
    fun `registration rejects duplicate keys and destination types`() {
        assertThrows(IllegalArgumentException::class.java) {
            DestinationSitemap(
                listOf(
                    registerDestination<TestDestinationA>(
                        key = "duplicate",
                        kind = PresentationKind.PAGE,
                        titleKey = { "a" }
                    ),
                    registerDestination<TestDestinationB>(
                        key = "duplicate",
                        kind = PresentationKind.PAGE,
                        titleKey = { "b" }
                    )
                )
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            DestinationSitemap(
                listOf(
                    registerDestination<TestDestinationA>(
                        key = "a",
                        kind = PresentationKind.PAGE,
                        titleKey = { "a" }
                    ),
                    registerDestination<TestDestinationA>(
                        key = "b",
                        kind = PresentationKind.PAGE,
                        titleKey = { "b" }
                    )
                )
            )
        }
    }

    @Test
    fun `validation catches a modal without semantic metadata`() {
        val sitemap = DestinationSitemap(
            listOf(
                registerDestination<TestModalDestination>(
                    key = "test_modal",
                    kind = PresentationKind.MODAL,
                    titleKey = { "test_modal" }
                )
            )
        )

        val errors = sitemap.validate()

        assertTrue(errors.any { "must declare modalKind" in it })
        assertTrue(errors.any { "must declare modalTagKey" in it })
    }

    @Test
    fun `relation validation detects cycles`() {
        val cyclic = ModalRelationTable(
            mapOf(
                ModalKind.SERIES_DETAIL to setOf(ModalKind.BOOK_DETAIL),
                ModalKind.BOOK_DETAIL to setOf(ModalKind.SERIES_DETAIL)
            )
        )

        val errors = cyclic.validate(MainDestinationCatalog.sitemap)

        assertTrue(errors.any { "cycle detected" in it })
    }

    @Test
    fun `dynamic destinations resolve title keys without embedding display data`() {
        val sitemap = MainDestinationCatalog.sitemap

        assertEquals(
            "settings_category",
            sitemap.titleKeyFor(SettingsCategoryDestination(OptionsCategory.GENERAL))
        )
        assertEquals(
            "book_details",
            sitemap.titleKeyFor(BookDetailDestination("lib-1", "book-1"))
        )
    }

    @Test
    fun `catalog pages expose semantic attributes that suppress duplicate modal tags`() {
        val sitemap = MainDestinationCatalog.sitemap

        assertEquals("series", sitemap.specFor(SeriesCatalogDestination("series:all")).attributeKey)
        assertEquals("author", sitemap.specFor(AuthorsCatalogDestination).attributeKey)
        assertEquals("collection", sitemap.specFor(CollectionsDestination).attributeKey)
    }

    private data object UnregisteredDestination : AppDestination

    private data object TestDestinationA : AppDestination

    private data object TestDestinationB : AppDestination

    private data object TestModalDestination : AppDestination
}
