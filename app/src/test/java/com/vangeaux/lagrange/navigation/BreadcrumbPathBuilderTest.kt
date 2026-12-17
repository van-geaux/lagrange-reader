package com.vangeaux.lagrange.navigation

import com.vangeaux.lagrange.BookCollectionKind
import com.vangeaux.lagrange.OptionsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BreadcrumbPathBuilderTest {
    private val builder = BreadcrumbPathBuilder(
        sitemap = MainDestinationCatalog.sitemap,
        modalRelations = MainDestinationCatalog.modalRelations
    )

    private val bookA = BookDetailDestination("lib-1", "book-a")
    private val bookB = BookDetailDestination("lib-1", "book-b")
    private val harry = BookDetailDestination("lib-1", "harry-potter")
    private val series = SeriesDetailDestination("series-hp")
    private val author1 = AuthorDetailDestination("author-1")
    private val author2 = AuthorDetailDestination("author-2")
    private val collection = CollectionDetailDestination(
        collectionKind = BookCollectionKind.COLLECTION,
        collectionId = "favorites"
    )

    private val labels = ModalContentLabelProvider { entry ->
        when (val destination = entry.destination) {
            bookA -> "Book A"
            bookB -> "Book B"
            harry -> "Harry Potter"
            series -> "Harry Potter Series"
            author1 -> "Author One"
            author2 -> "Author Two"
            collection -> "Favorites"
            else -> null
        }
    }

    @Test
    fun `primary root alone has no breadcrumb`() {
        val state = NavigationState.initial()

        assertTrue(builder.build(state, labels).isEmpty)
    }

    @Test
    fun `nested pages show their real page path without a modal tag`() {
        val state = NavigationState.initial()
            .navigate(CollectionsDestination)
            .navigate(OptionsDestination)
            .navigate(SettingsCategoryDestination(OptionsCategory.GENERAL))

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.Page(CollectionsDestination, "collections"),
                BreadcrumbNode.Page(OptionsDestination, "options"),
                BreadcrumbNode.Page(
                    SettingsCategoryDestination(OptionsCategory.GENERAL),
                    "settings_category"
                )
            ),
            builder.build(state, labels).nodes
        )
    }

    @Test
    fun `settings subpage keeps every canonical page segment`() {
        val state = NavigationState.initial(PrimaryRoot.ME)
            .navigate(OptionsDestination)
            .navigate(SettingsCategoryDestination(OptionsCategory.PLAYBACK))
            .navigate(SettingsSubpageDestination(OptionsCategory.PLAYBACK, "android_auto"))

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.ME, "me"),
                BreadcrumbNode.Page(OptionsDestination, "options"),
                BreadcrumbNode.Page(
                    SettingsCategoryDestination(OptionsCategory.PLAYBACK),
                    "settings_category"
                ),
                BreadcrumbNode.Page(
                    SettingsSubpageDestination(OptionsCategory.PLAYBACK, "android_auto"),
                    "settings_subpage"
                )
            ),
            builder.build(state, labels).nodes
        )
    }

    @Test
    fun `a modal detour is not promoted into the page path after a later page opens`() {
        val genrePage = GenreBooksDestination("science")
        val state = NavigationState.initial()
            .navigate(harry)
            .navigate(genrePage)

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.Page(genrePage, "genre_books")
            ),
            builder.build(state, labels).nodes
        )
    }

    @Test
    fun `single book modal shows page context book tag and book title`() {
        val state = NavigationState.initial().navigate(harry)
        val path = builder.build(state, labels)

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.ModalTag(ModalKind.BOOK_DETAIL, "book_details"),
                BreadcrumbNode.ModalContent(
                    entryId = state.currentEntry.id,
                    destination = harry,
                    label = "Harry Potter",
                    fallbackTitleKey = "book_details"
                )
            ),
            path.nodes
        )
    }

    @Test
    fun `author series book chain keeps only the first modal tag`() {
        val state = NavigationState.initial()
            .navigate(author1)
            .navigate(series)
            .navigate(harry)
        val path = builder.build(state, labels)

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.ModalTag(ModalKind.AUTHOR_DETAIL, "author"),
                BreadcrumbNode.ModalContent(
                    state.currentStack[1].id,
                    author1,
                    "Author One",
                    "author"
                ),
                BreadcrumbNode.ModalContent(
                    state.currentStack[2].id,
                    series,
                    "Harry Potter Series",
                    "series"
                ),
                BreadcrumbNode.ModalContent(
                    state.currentStack[3].id,
                    harry,
                    "Harry Potter",
                    "book_details"
                )
            ),
            path.nodes
        )
        assertEquals(1, path.nodes.count { it is BreadcrumbNode.ModalTag })
    }

    @Test
    fun `collection list stays page and collection detail can nest series and book`() {
        val state = NavigationState.initial()
            .navigate(CollectionsDestination)
            .navigate(collection)
            .navigate(series)
            .navigate(harry)
        val path = builder.build(state, labels)

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.Page(CollectionsDestination, "collections"),
                BreadcrumbNode.ModalContent(
                    state.currentStack[2].id,
                    collection,
                    "Favorites",
                    "collection_detail"
                ),
                BreadcrumbNode.ModalContent(
                    state.currentStack[3].id,
                    series,
                    "Harry Potter Series",
                    "series"
                ),
                BreadcrumbNode.ModalContent(
                    state.currentStack[4].id,
                    harry,
                    "Harry Potter",
                    "book_details"
                )
            ),
            path.nodes
        )
    }

    @Test
    fun `series catalog suppresses duplicate series tag before series detail`() {
        val state = NavigationState.initial(PrimaryRoot.ME)
            .navigate(SeriesCatalogDestination("series:all"))
            .navigate(series)

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.ME, "me"),
                BreadcrumbNode.Page(SeriesCatalogDestination("series:all"), "series"),
                BreadcrumbNode.ModalContent(
                    state.currentStack.last().id,
                    series,
                    "Harry Potter Series",
                    "series"
                )
            ),
            builder.build(state, labels).nodes
        )
    }

    @Test
    fun `authors catalog suppresses duplicate author attribute tag`() {
        val state = NavigationState.initial(PrimaryRoot.ME)
            .navigate(AuthorsCatalogDestination)
            .navigate(author1)

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.ME, "me"),
                BreadcrumbNode.Page(AuthorsCatalogDestination, "authors"),
                BreadcrumbNode.ModalContent(
                    state.currentStack.last().id,
                    author1,
                    "Author One",
                    "author"
                )
            ),
            builder.build(state, labels).nodes
        )
    }

    @Test
    fun `book to series resets the semantic chain instead of using book as parent`() {
        val state = NavigationState.initial()
            .navigate(harry)
            .navigate(series)
        val path = builder.build(state, labels)

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.ModalTag(ModalKind.SERIES_DETAIL, "series"),
                BreadcrumbNode.ModalContent(
                    state.currentStack.last().id,
                    series,
                    "Harry Potter Series",
                    "series"
                )
            ),
            path.nodes
        )
        assertEquals(
            listOf(HomeDestination, harry, series),
            state.currentStack.map { it.destination }
        )
    }

    @Test
    fun `repeated book author navigation keeps history and recomputes breadcrumb after each pop`() {
        val state = NavigationState.initial()
            .navigate(bookA)
            .navigate(author1)
            .navigate(bookB)
            .navigate(author2)

        val atAuthor = builder.build(state, labels)
        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.ModalTag(ModalKind.AUTHOR_DETAIL, "author"),
                BreadcrumbNode.ModalContent(
                    state.currentStack.last().id,
                    author2,
                    "Author Two",
                    "author"
                )
            ),
            atAuthor.nodes
        )

        val atBookB = builder.build(state.pop()!!, labels)
        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.ModalTag(ModalKind.AUTHOR_DETAIL, "author"),
                BreadcrumbNode.ModalContent(
                    state.currentStack[2].id,
                    author1,
                    "Author One",
                    "author"
                ),
                BreadcrumbNode.ModalContent(
                    state.currentStack[3].id,
                    bookB,
                    "Book B",
                    "book_details"
                )
            ),
            atBookB.nodes
        )

        val atAuthor1 = builder.build(state.pop()!!.pop()!!, labels)
        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.ModalTag(ModalKind.AUTHOR_DETAIL, "author"),
                BreadcrumbNode.ModalContent(
                    state.currentStack[2].id,
                    author1,
                    "Author One",
                    "author"
                )
            ),
            atAuthor1.nodes
        )

        val atBookA = builder.build(state.pop()!!.pop()!!.pop()!!, labels)
        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.ModalTag(ModalKind.BOOK_DETAIL, "book_details"),
                BreadcrumbNode.ModalContent(
                    state.currentStack[1].id,
                    bookA,
                    "Book A",
                    "book_details"
                )
            ),
            atBookA.nodes
        )
    }

    @Test
    fun `author book series retains author while dropping the invalid book parent`() {
        val state = NavigationState.initial()
            .navigate(author1)
            .navigate(harry)
            .navigate(series)

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.ModalTag(ModalKind.AUTHOR_DETAIL, "author"),
                BreadcrumbNode.ModalContent(
                    state.currentStack[1].id,
                    author1,
                    "Author One",
                    "author"
                ),
                BreadcrumbNode.ModalContent(
                    state.currentStack[3].id,
                    series,
                    "Harry Potter Series",
                    "series"
                )
            ),
            builder.build(state, labels).nodes
        )
    }

    @Test
    fun `author book series book continues the recovered author chain`() {
        val state = NavigationState.initial()
            .navigate(author1)
            .navigate(harry)
            .navigate(series)
            .navigate(bookB)

        assertEquals(
            listOf(
                BreadcrumbNode.ModalTag(ModalKind.AUTHOR_DETAIL, "author"),
                BreadcrumbNode.ModalContent(
                    state.currentStack[1].id,
                    author1,
                    "Author One",
                    "author"
                ),
                BreadcrumbNode.ModalContent(
                    state.currentStack[3].id,
                    series,
                    "Harry Potter Series",
                    "series"
                ),
                BreadcrumbNode.ModalContent(
                    state.currentStack[4].id,
                    bookB,
                    "Book B",
                    "book_details"
                )
            ),
            builder.build(state, labels).nodes.drop(1)
        )
    }

    @Test
    fun `collection book series retains collection without treating book as parent`() {
        val state = NavigationState.initial()
            .navigate(CollectionsDestination)
            .navigate(collection)
            .navigate(bookA)
            .navigate(series)

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.Page(CollectionsDestination, "collections"),
                BreadcrumbNode.ModalContent(
                    state.currentStack[2].id,
                    collection,
                    "Favorites",
                    "collection_detail"
                ),
                BreadcrumbNode.ModalContent(
                    state.currentStack[4].id,
                    series,
                    "Harry Potter Series",
                    "series"
                )
            ),
            builder.build(state, labels).nodes
        )
    }

    @Test
    fun `series book series does not produce a cyclic breadcrumb`() {
        val series2 = SeriesDetailDestination("series-2")
        val state = NavigationState.initial()
            .navigate(series)
            .navigate(harry)
            .navigate(series2)
        val path = builder.build(state)

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.ModalTag(ModalKind.SERIES_DETAIL, "series"),
                BreadcrumbNode.ModalContent(
                    state.currentStack.last().id,
                    series2,
                    null,
                    "series"
                )
            ),
            path.nodes
        )
    }

    @Test
    fun `same modal kind cannot appear twice even if relation permits it`() {
        val relations = ModalRelationTable(
            mapOf(ModalKind.BOOK_DETAIL to setOf(ModalKind.BOOK_DETAIL))
        )
        val localBuilder = BreadcrumbPathBuilder(
            sitemap = MainDestinationCatalog.sitemap,
            modalRelations = relations
        )
        val state = NavigationState.initial()
            .navigate(bookA)
            .navigate(bookB)

        val path = localBuilder.build(state, labels)

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.ModalTag(ModalKind.BOOK_DETAIL, "book_details"),
                BreadcrumbNode.ModalContent(
                    state.currentStack.last().id,
                    bookB,
                    "Book B",
                    "book_details"
                )
            ),
            path.nodes
        )
    }

    @Test
    fun `series neighbor content replacement keeps parent modal and updates book title`() {
        val state = NavigationState.initial()
            .navigate(series)
            .navigate(bookA)
            .replaceTop(bookB)
        val path = builder.build(state, labels)

        assertEquals(
            listOf(
                BreadcrumbNode.Primary(PrimaryRoot.HOME, "home"),
                BreadcrumbNode.ModalTag(ModalKind.SERIES_DETAIL, "series"),
                BreadcrumbNode.ModalContent(
                    state.currentStack[1].id,
                    series,
                    "Harry Potter Series",
                    "series"
                ),
                BreadcrumbNode.ModalContent(
                    state.currentStack.last().id,
                    bookB,
                    "Book B",
                    "book_details"
                )
            ),
            path.nodes
        )
        assertEquals(series, state.pop()!!.currentEntry.destination)
    }

    @Test
    fun `missing content label falls back to the sitemap title key`() {
        val state = NavigationState.initial().navigate(harry)

        val nodes = builder.build(state).nodes
        val content = nodes.last() as BreadcrumbNode.ModalContent

        assertNull(content.label)
        assertEquals("book_details", content.fallbackTitleKey)
    }

    @Test
    fun `breadcrumb uses active primary context instead of intermediate page title`() {
        val state = NavigationState.initial(PrimaryRoot.SEARCH)
            .navigate(CollectionsDestination)
            .navigate(harry)

        val nodes = builder.build(state, labels).nodes

        assertEquals(
            BreadcrumbNode.Primary(PrimaryRoot.SEARCH, "search"),
            nodes.first()
        )
        assertEquals(
            BreadcrumbNode.Page(CollectionsDestination, "collections"),
            nodes[1]
        )
        assertEquals(
            BreadcrumbNode.ModalTag(ModalKind.BOOK_DETAIL, "book_details"),
            nodes[2]
        )
    }
}
