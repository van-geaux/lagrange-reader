package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogFiltersTest {
    @Test
    fun `empty series cover projection does not read book catalog`() {
        val books = object : AbstractList<BookSummary>() {
            override val size = 1
            override fun get(index: Int): BookSummary =
                throw AssertionError("No book should be read for an empty series list")
        }
        assertTrue(enrichSeriesCoverAspects(emptyList(), books).isEmpty())
    }

    @Test
    fun `series format enrichment reads catalog input only once`() {
        val catalog = List(500) { i ->
            BookSummary("lib", "book-$i", null, "Book $i", seriesId = "series-${i % 50}", format = "epub")
        }
        var reads = 0
        val counted = object : AbstractList<BookSummary>() {
            override val size = catalog.size
            override fun get(index: Int): BookSummary {
                reads++
                return catalog[index]
            }
        }
        val series = List(50) { i -> SeriesSummary(id = "series-$i", name = "Series $i") }

        val enriched = enrichSeriesAvailableFormats(series, counted)

        assertEquals(series.size, enriched.size)
        assertTrue(enriched.all { it.availableFormats == listOf("EPUB") })
        assertEquals("book catalog reads", catalog.size, reads)
    }

    @Test
    fun `series formats preserve ID or name matches without trimming names`() {
        val books = listOf(
            BookSummary("lib", "both", "f1", "Both", seriesId = "same", seriesName = "arCs", format = "epub", localPath = "/a"),
            BookSummary("lib", "name", "f2", "Name", seriesId = "other", seriesName = "ARCS", format = "pdf", localPath = "/b"),
            BookSummary("lib", "id", "f3", "ID", seriesId = "same", seriesName = "Other", format = "cbz"),
            BookSummary("lib", "spaces", null, "Spaced", seriesName = " Arcs ", format = "mobi")
        )
        val series = SeriesSummary(id = "same", name = "Arcs")
        val result = enrichSeriesAvailableFormats(listOf(series), books).single()
        assertEquals(setOf("EPUB", "PDF", "CBZ"), result.availableFormats.toSet())
        assertEquals(setOf("EPUB", "PDF"), result.downloadedFormats.toSet())
    }

    @Test
    fun `unread marker only applies to books without progress or read status`() {
        assertTrue(BookSummary("library", "unread", null, "Unread").isUnread())
        assertFalse(
            BookSummary("library", "started", null, "Started", progressPercent = 10f).isUnread()
        )
        assertFalse(
            BookSummary("library", "finished", null, "Finished", isRead = true).isUnread()
        )
    }
    @Test
    fun `book and series filters round trip through storage`() {
        val bookFilter = BookBrowseFilter(
            title = "Dune",
            genre = "Science fiction",
            readStatus = BookReadFilter.IN_PROGRESS,
            format = BookFormatFilter.EPUB,
            sort = BookSortOption.LAST_READ,
            direction = SortDirection.DESCENDING
        )
        assertEquals(bookFilter, bookBrowseFilterFromStorage(bookFilter.toStorageValue()))

        val seriesFilter = SeriesCatalogFilter(
            query = "Dune",
            author = "Terry Pratchett",
            genre = "Fantasy",
            libraryId = "library-1",
            completion = SeriesCompletionFilter.IN_PROGRESS,
            libraryIds = setOf("library-1", "library-2"),
            completions = setOf(SeriesCompletionFilter.NOT_STARTED, SeriesCompletionFilter.COMPLETE),
            sort = SeriesSortOption.READ_PROGRESS,
            direction = SortDirection.DESCENDING
        )
        assertEquals(seriesFilter, seriesCatalogFilterFromStorage(seriesFilter.toStorageValue()))
        assertEquals(
            listOf(
                "author" to "Terry Pratchett",
                "genre" to "Fantasy",
                "libraryId" to "library-1",
                "libraryId" to "library-2",
                "completionStatus" to "not_started",
                "completionStatus" to "complete"
            ),
            seriesFilter.toSeriesQueryParameters()
        )
        assertEquals(null, bookBrowseFilterFromStorage("not-json"))
        assertEquals(null, seriesCatalogFilterFromStorage("not-json"))
    }

    @Test
    fun `multi-select filter values round trip and all is exclusive`() {
        val filter = BookBrowseFilter(
            readStatuses = setOf(BookReadFilter.UNREAD, BookReadFilter.IN_PROGRESS),
            formats = setOf(BookFormatFilter.EPUB, BookFormatFilter.PDF)
        )

        assertEquals(filter, bookBrowseFilterFromStorage(filter.toStorageValue()))
        assertEquals(
            setOf(BookReadFilter.ALL),
            toggleExclusiveFilterSelection(filter.effectiveReadStatuses, BookReadFilter.ALL, BookReadFilter.ALL)
        )
        assertEquals(
            setOf(BookFormatFilter.EPUB),
            toggleExclusiveFilterSelection(setOf(BookFormatFilter.ALL), BookFormatFilter.EPUB, BookFormatFilter.ALL)
        )
    }

    @Test
    fun `book filter produces server group rules and official sort fields`() {
        val filter = BookBrowseFilter(
            title = "Dune",
            readStatus = BookReadFilter.IN_PROGRESS,
            format = BookFormatFilter.EPUB,
            sort = BookSortOption.LAST_READ,
            direction = SortDirection.DESCENDING
        )

        val json = filter.toServerFilter() ?: error("expected filter rules")
        assertEquals("group", json.getString("type"))
        assertEquals("AND", json.getString("join"))
        val rules = json.getJSONArray("rules")
        assertEquals(3, rules.length())
        assertEquals("title", rules.getJSONObject(0).getString("field"))
        assertEquals("contains", rules.getJSONObject(0).getString("operator"))
        assertEquals("isInProgress", rules.getJSONObject(1).getString("operator"))
        assertEquals("includesAny", rules.getJSONObject(2).getString("operator"))
        assertEquals("lastReadAt", BookSortOption.LAST_READ.serverField)
        assertEquals("desc", SortDirection.DESCENDING.serverValue)
        assertTrue("cb7" in BookFormatFilter.COMIC.serverValues)
    }

    @Test
    fun `multiple reading statuses become an OR subgroup and formats stay includesAny`() {
        val rules = BookBrowseFilter(
            readStatuses = setOf(BookReadFilter.UNREAD, BookReadFilter.FINISHED),
            formats = setOf(BookFormatFilter.EPUB, BookFormatFilter.PDF)
        ).toServerFilter()?.getJSONArray("rules") ?: error("expected rules")

        val statusGroup = rules.getJSONObject(0)
        assertEquals("OR", statusGroup.getString("join"))
        assertEquals(2, statusGroup.getJSONArray("rules").length())
        val formatRule = rules.getJSONObject(1)
        assertEquals("includesAny", formatRule.getString("operator"))
        assertEquals(setOf("epub", "pdf"), formatRule.getJSONArray("value").let { values ->
            buildSet { repeat(values.length()) { add(values.getString(it)) } }
        })
    }

    @Test
    fun `default book filter does not send a filter group`() {
        assertFalse(BookBrowseFilter().isActive)
        assertTrue(BookBrowseFilter().toServerFilter() == null)
    }

    @Test
    fun `genre book filter uses the official relation rule contract`() {
        val rules = BookBrowseFilter(genre = "Science fiction")
            .toServerFilter()
            ?.getJSONArray("rules")
            ?: error("expected genre rule")

        assertEquals(1, rules.length())
        val rule = rules.getJSONObject(0)
        assertEquals("genre", rule.getString("field"))
        assertEquals("includesAny", rule.getString("operator"))
        assertEquals("Science fiction", rule.getJSONArray("value").getString(0))
    }

    @Test
    fun `author book filter uses the official relation rule contract`() {
        val rule = BookBrowseFilter(author = "Terry Pratchett")
            .toServerFilter()
            ?.getJSONArray("rules")
            ?.getJSONObject(0)
            ?: error("expected author rule")

        assertEquals("author", rule.getString("field"))
        assertEquals("includesAny", rule.getString("operator"))
        assertEquals("Terry Pratchett", rule.getJSONArray("value").getString(0))
    }

    @Test
    fun `local books apply title status format and sort filters`() {
        val books = listOf(
            BookSummary("library", "1", "file-1", "Zeta", author = "Author", mediaKind = MediaKind.EPUB, progressPercent = 40f),
            BookSummary("library", "2", "file-2", "Alpha", author = "Author", mediaKind = MediaKind.PDF, isRead = true),
            BookSummary("library", "3", "file-3", "Dune", author = "Other", mediaKind = MediaKind.EPUB)
        )

        val result = filterAndSortLocalBooks(
            books,
            BookBrowseFilter(
                title = "dune",
                format = BookFormatFilter.EPUB,
                sort = BookSortOption.TITLE
            )
        )

        assertEquals(listOf("3"), result.map { it.id })
        assertTrue(filterAndSortLocalBooks(books, BookBrowseFilter(readStatus = BookReadFilter.FINISHED)).map { it.id }.contains("2"))
    }

    @Test
    fun `local books filter by genre and sort by progress and last read`() {
        val books = listOf(
            BookSummary(
                "library", "unread", "file-unread", "Unread", genres = listOf("Fantasy"),
                progressPercent = 0f, lastReadAtMillis = 100L
            ),
            BookSummary(
                "library", "reading", "file-reading", "Reading", genres = listOf("Fantasy"),
                progressPercent = 60f, lastReadAtMillis = 300L
            ),
            BookSummary(
                "library", "read", "file-read", "Read", genres = listOf("History"),
                progressPercent = 100f, isRead = true, lastReadAtMillis = 200L
            )
        )

        assertEquals(
            listOf("reading", "unread"),
            filterAndSortLocalBooks(
                books,
                BookBrowseFilter(genre = "fant", sort = BookSortOption.READ_PROGRESS, direction = SortDirection.DESCENDING)
            ).map { it.id }
        )
        assertEquals(
            listOf("reading", "unread"),
            filterAndSortLocalBooks(
                books,
                BookBrowseFilter(genre = "fant", sort = BookSortOption.LAST_READ, direction = SortDirection.DESCENDING)
            ).map { it.id }
        )
    }

    @Test
    fun `local books match any selected reading status and format`() {
        val books = listOf(
            BookSummary("library", "unread", null, "Unread", mediaKind = MediaKind.EPUB),
            BookSummary("library", "reading", null, "Reading", mediaKind = MediaKind.PDF, progressPercent = 40f),
            BookSummary("library", "finished", null, "Finished", mediaKind = MediaKind.AUDIO, isRead = true)
        )

        val result = filterAndSortLocalBooks(
            books,
            BookBrowseFilter(
                readStatuses = setOf(BookReadFilter.UNREAD, BookReadFilter.FINISHED),
                formats = setOf(BookFormatFilter.EPUB, BookFormatFilter.AUDIO)
            )
        )
        assertEquals(listOf("unread", "finished"), result.map { it.id })
    }

    @Test
    fun `series filter applies genre and exact completion states`() {
        val series = listOf(
            SeriesSummary("none", "None", bookCount = 2, readCount = 0, genres = listOf("Fantasy")),
            SeriesSummary("partial", "Partial", bookCount = 2, readCount = 1, genres = listOf("Fantasy")),
            SeriesSummary("complete", "Complete", bookCount = 2, readCount = 2, genres = listOf("Fantasy")),
            SeriesSummary("other", "Other", bookCount = 1, readCount = 1, genres = listOf("History"))
        )

        assertEquals(
            listOf("none"),
            filterAndSortSeriesCatalog(
                series,
                SeriesCatalogFilter(genre = "fant", completion = SeriesCompletionFilter.NOT_STARTED)
            ).map { it.id }
        )
        assertEquals(
            listOf("partial"),
            filterAndSortSeriesCatalog(
                series,
                SeriesCatalogFilter(genre = "fant", completion = SeriesCompletionFilter.IN_PROGRESS)
            ).map { it.id }
        )
        assertEquals(
            listOf("complete"),
            filterAndSortSeriesCatalog(
                series,
                SeriesCatalogFilter(genre = "fant", completion = SeriesCompletionFilter.COMPLETE)
            ).map { it.id }
        )
    }

    @Test
    fun `series filter matches any selected completion state`() {
        val series = listOf(
            SeriesSummary("none", "None", bookCount = 2, readCount = 0),
            SeriesSummary("partial", "Partial", bookCount = 2, readCount = 1),
            SeriesSummary("complete", "Complete", bookCount = 2, readCount = 2)
        )

        assertEquals(
            listOf("complete", "none"),
            filterAndSortSeriesCatalog(
                series,
                SeriesCatalogFilter(
                    completions = setOf(SeriesCompletionFilter.NOT_STARTED, SeriesCompletionFilter.COMPLETE)
                )
            ).map { it.id }
        )
    }

    @Test
    fun `series catalog pages keep same series ids distinct across selected libraries`() {
        val merged = mergeSeriesCatalogPages(
            listOf(
                SeriesCatalogPage(
                    items = listOf(SeriesSummary("series-0", "Manga O", libraryId = "manga")),
                    total = 1,
                    page = 0,
                    size = 1
                ),
                SeriesCatalogPage(
                    items = listOf(SeriesSummary("series-0", "Comic O", libraryId = "comic")),
                    total = 1,
                    page = 0,
                    size = 1
                )
            )
        )

        assertEquals(listOf("Manga O", "Comic O"), merged.items.map { it.name })
    }

    @Test
    fun `series catalog pages merge separate OR requests without duplicates`() {
        val merged = mergeSeriesCatalogPages(
            listOf(
                SeriesCatalogPage(
                    items = listOf(SeriesSummary("shared", "Shared"), SeriesSummary("one", "One")),
                    total = 2,
                    page = 0,
                    size = 2
                ),
                SeriesCatalogPage(
                    items = listOf(SeriesSummary("shared", "Shared"), SeriesSummary("two", "Two")),
                    total = 2,
                    page = 0,
                    size = 2
                )
            )
        )

        assertEquals(listOf("shared", "one", "two"), merged.items.map { it.id })
        assertEquals(4, merged.total)
    }

    @Test
    fun `series display sort is global across the loaded catalog`() {
        val items = listOf(
            SeriesSummary("library-b-2", "Yu-Gi-Oh! Zexal"),
            SeriesSummary("library-a-1", "100 Bullets"),
            SeriesSummary("library-b-1", "30 Days of Night")
        )

        assertEquals(
            listOf("100 Bullets", "30 Days of Night", "Yu-Gi-Oh! Zexal"),
            sortSeriesCatalogItems(items, SeriesCatalogFilter(sort = SeriesSortOption.NAME)).map { it.name }
        )
    }
}
