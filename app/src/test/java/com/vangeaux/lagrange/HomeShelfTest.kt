package com.vangeaux.lagrange

import androidx.compose.ui.unit.dp
import com.vangeaux.lagrange.provider.komga.komgaReadState
import com.vangeaux.lagrange.provider.komga.komgaReadActivityMillis
import com.vangeaux.lagrange.provider.komga.komgaReaderProgressBook
import com.vangeaux.lagrange.provider.komga.komgaReaderPageIndex
import com.vangeaux.lagrange.provider.komga.komgaProgressionLocatorJson
import com.vangeaux.lagrange.provider.komga.komgaProgressEndpoint
import com.vangeaux.lagrange.provider.komga.komgaDownloadedEpubFile
import com.vangeaux.lagrange.provider.komga.komgaLocalReaderBook
import com.vangeaux.lagrange.provider.komga.komgaOfflineBrowserState
import com.vangeaux.lagrange.provider.komga.komgaMergeDownloadedBooks
import com.vangeaux.lagrange.provider.komga.komgaCachedSeriesCatalogFromBooks
import com.vangeaux.lagrange.provider.komga.komgaCachedSeriesDetailFromBooks
import com.vangeaux.lagrange.provider.komga.komgaBookProjection
import com.vangeaux.lagrange.provider.komga.komgaBookSearchPayload
import com.vangeaux.lagrange.provider.komga.komgaBookSearchPath
import com.vangeaux.lagrange.provider.komga.komgaSeriesSearchPayload
import com.vangeaux.lagrange.provider.komga.komgaSeriesSearchPath
import com.vangeaux.lagrange.provider.komga.komgaHttpClientFollowsRedirects
import androidx.compose.ui.unit.dp
import com.vangeaux.lagrange.provider.komga.komgaHomeSeriesPath
import com.vangeaux.lagrange.provider.komga.komgaCatalogPageNumbers
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONObject

class HomeShelfTest {
    @Test
    fun `komga catalog page plan reuses first page and covers the complete total`() {
        assertEquals(1..53, komgaCatalogPageNumbers(total = 5_400, pageSize = 100))
        assertEquals(IntRange.EMPTY, komgaCatalogPageNumbers(total = 100, pageSize = 100))
        assertEquals(IntRange.EMPTY, komgaCatalogPageNumbers(total = null, pageSize = 100))
    }

    @Test
    fun `provider On Deck suppresses stale active and completed books`() {
        val unread = seriesBook("unread", 1.0, status = BookReadStatus.UNREAD)
        val wanted = seriesBook("wanted", 2.0, status = BookReadStatus.WANT_TO_READ)
        val onHold = seriesBook("on-hold", 3.0, status = BookReadStatus.ON_HOLD)
        val abandoned = seriesBook("abandoned", 4.0, status = BookReadStatus.ABANDONED)
        val reading = seriesBook("reading", 5.0, status = BookReadStatus.READING)
        val rereading = seriesBook("rereading", 6.0, status = BookReadStatus.REREADING)
        val readFlag = seriesBook("read-flag", 7.0, status = BookReadStatus.UNREAD, isRead = true)
        val readStatus = seriesBook("read-status", 8.0, status = BookReadStatus.READ)
        val skimmed = seriesBook("skimmed", 9.0, status = BookReadStatus.SKIMMED)

        assertEquals(
            listOf(unread, wanted, onHold, abandoned),
            visibleProviderOnDeckBooks(
                listOf(
                    unread,
                    wanted,
                    onHold,
                    abandoned,
                    reading,
                    rereading,
                    readFlag,
                    readStatus,
                    skimmed
                )
            )
        )
    }

    @Test
    fun `provider On Deck uses current local status by file then book identity`() {
        val providerReading = seriesBook("reading", 1.0, status = BookReadStatus.UNREAD)
        val providerCompleted = seriesBook("completed", 2.0, status = BookReadStatus.WANT_TO_READ)
            .copy(fileId = "provider-file-completed")
        val providerVisible = seriesBook("visible", 3.0, status = BookReadStatus.UNREAD)
        val currentBooks = listOf(
            providerReading.copy(readStatus = BookReadStatus.READING),
            providerCompleted.copy(
                fileId = "current-file-completed",
                readStatus = BookReadStatus.READ,
                isRead = true
            ),
            providerVisible.copy(readStatus = BookReadStatus.UNREAD)
        )

        assertEquals(
            listOf(providerVisible),
            visibleProviderOnDeckBooks(
                providerBooks = listOf(providerReading, providerCompleted, providerVisible),
                currentBooks = currentBooks
            )
        )
    }

    @Test
    fun `provider On Deck prefers a same-library status match`() {
        val provider = seriesBook("shared", 1.0, status = BookReadStatus.UNREAD)
            .copy(fileId = null, libraryId = "lib-a")
        val otherLibraryCompleted = provider.copy(
            libraryId = "lib-b",
            readStatus = BookReadStatus.READ,
            isRead = true
        )
        val sameLibraryUnread = provider.copy(readStatus = BookReadStatus.UNREAD)

        assertEquals(
            listOf(provider),
            visibleProviderOnDeckBooks(
                providerBooks = listOf(provider),
                currentBooks = listOf(otherLibraryCompleted, sameLibraryUnread)
            )
        )
    }

    @Test
    fun `provider On Deck ignores a matching status from another library`() {
        val provider = seriesBook("shared", 1.0, status = BookReadStatus.UNREAD)
            .copy(fileId = "shared-file", libraryId = "lib-a")
        val otherLibraryCompleted = provider.copy(
            libraryId = "lib-b",
            readStatus = BookReadStatus.READ,
            isRead = true
        )

        assertEquals(
            listOf(provider),
            visibleProviderOnDeckBooks(
                providerBooks = listOf(provider),
                currentBooks = listOf(otherLibraryCompleted)
            )
        )
    }

    @Test
    fun `komga book search uses the native list endpoint and payload`() {
        assertEquals(
            "/api/v1/books/list?page=0&size=100&sort=metadata.title,asc",
            komgaBookSearchPath()
        )
        assertEquals(
            "The Expanse",
            JSONObject(komgaBookSearchPayload("  The Expanse  ")).getString("fullTextSearch")
        )
    }

    @Test
    fun `komga series catalog uses the native series list endpoint`() {
        val payload = JSONObject(
            komgaSeriesSearchPayload(
                SeriesCatalogFilter(query = "Batman", genre = "Action"),
                libraryId = "library-1"
            )
        )
        assertEquals("/api/v1/series/list?unpaged=true&sort=metadata.title,asc", komgaSeriesSearchPath())
        assertEquals("Batman", payload.getString("fullTextSearch"))
        assertEquals(
            "library-1",
            payload.getJSONObject("condition").getJSONArray("allOf")
                .getJSONObject(0).getJSONObject("libraryId").getString("value")
        )
    }

    @Test
    fun `komga server probing does not follow redirects`() {
        assertFalse(komgaHttpClientFollowsRedirects())
    }

    @Test
    fun `komga Home uses bounded added and updated series endpoints`() {
        assertEquals("/api/v1/series/new?page=0&size=8", komgaHomeSeriesPath(updated = false))
        assertEquals("/api/v1/series/updated?page=0&size=8", komgaHomeSeriesPath(updated = true))
    }

    @Test
    fun `generated On deck requires the synced provider setting`() {
        val books = listOf(
            seriesBook("read", 1.0, status = BookReadStatus.READ, isRead = true),
            seriesBook("next", 2.0)
        )

        assertTrue(generatedOnDeckBooks(books, enabled = false, limit = null).isEmpty())
        assertEquals(listOf("next"), generatedOnDeckBooks(books, enabled = true, limit = null).map { it.id })
    }

    @Test
    fun `recently updated series See all retains the complete Home catalog`() {
        val novel = seriesBook("novel", 1.0).copy(
            libraryId = "books",
            seriesId = "novel-series",
            seriesName = "Novel series",
            updatedAtMillis = 400L
        )
        val comic = seriesBook("comic", 1.0).copy(
            libraryId = "comics",
            seriesId = "comic-series",
            seriesName = "Comic series",
            updatedAtMillis = 300L
        )

        val source = homeSeriesSeeAllSourceBooks(
            section = HomeSection.RECENTLY_UPDATED_SERIES,
            completeCatalog = listOf(novel, comic),
            fetchedRecentPage = listOf(comic)
        )

        assertEquals(
            listOf("novel-series", "comic-series"),
            homeSeriesSummaries(source, useUpdatedAt = true).map { it.id }
        )
    }

    @Test
    fun `komga reading activity prefers progress modification time and falls back to read date`() {
        assertEquals(
            1_791_201_600_000L,
            komgaReadActivityMillis(
                JSONObject(
                    """{"lastModified":"2026-10-05T12:00:00Z","readDate":"2026-10-04T12:00:00Z"}"""
                )
            )
        )
        assertEquals(
            1_791_115_200_000L,
            komgaReadActivityMillis(JSONObject("""{"readDate":"2026-10-04T12:00:00Z"}"""))
        )
    }

    @Test
    fun `currently reading sorts newest reading activity first`() {
        val undatedHighProgress = seriesBook(
            "book-undated",
            index = 1.0,
            status = BookReadStatus.READING
        ).copy(progressPercent = 95f)
        val older = seriesBook("book-older", index = 2.0, status = BookReadStatus.READING)
            .copy(lastReadAtMillis = 100L, progressPercent = 90f)
        val newest = seriesBook("book-newest", index = 3.0, status = BookReadStatus.REREADING)
            .copy(lastReadAtMillis = 300L, progressPercent = 1f)
        val middle = seriesBook("book-middle", index = 4.0, status = BookReadStatus.READING)
            .copy(lastReadAtMillis = 200L, progressPercent = 10f)

        assertEquals(
            listOf(newest, middle, older, undatedHighProgress),
            currentlyReadingBooks(listOf(undatedHighProgress, older, newest, middle), limit = null)
        )
        assertEquals(
            listOf(newest, middle, older, undatedHighProgress),
            sortCurrentlyReadingBooks(listOf(undatedHighProgress, older, newest, middle))
        )
    }

    @Test
    fun `provider currently reading shelf renders books without local reading status`() {
        val serverBook = seriesBook("server-progress", 1.0, status = BookReadStatus.UNREAD)
            .copy(lastReadAtMillis = 900L, serverLastReadAtMillis = 900L)
        val localReading = seriesBook("local-reading", 2.0, status = BookReadStatus.READING)
        val shelves = HomeShelfData(
            booksBySection = mapOf(HomeSection.CURRENTLY_READING to listOf(serverBook)),
            isAggregatedAcrossLibraries = true
        )

        assertEquals(
            listOf(serverBook),
            homeCurrentlyReadingBooks(
                books = listOf(localReading),
                providerShelves = shelves,
                downloadedLocalBooks = emptyList(),
                usesLocalBooksAsHome = false
            )
        )
    }

    @Test
    fun `local-books Home currently-reading shelf uses downloaded progress only`() {
        val catalogBook = seriesBook("catalog-book", 1.0, status = BookReadStatus.READING)
            .copy(lastReadAtMillis = 100L)
        val downloadedBook = seriesBook("downloaded-book", 2.0, status = BookReadStatus.READING)
            .copy(lastReadAtMillis = 200L)
        val completedDownload = seriesBook("completed-download", 3.0, status = BookReadStatus.READ)
        val downloadedBooks = listOf(completedDownload, downloadedBook)

        assertEquals(
            listOf(downloadedBook),
            homeCurrentlyReadingBooks(
                books = listOf(catalogBook),
                providerShelves = HomeShelfData(),
                downloadedLocalBooks = downloadedBooks,
                usesLocalBooksAsHome = true
            )
        )
        assertEquals(
            listOf(catalogBook),
            homeCurrentlyReadingBooks(
                books = listOf(catalogBook),
                providerShelves = HomeShelfData(),
                downloadedLocalBooks = downloadedBooks,
                usesLocalBooksAsHome = false
            )
        )
        assertEquals(
            emptyList<BookSummary>(),
            homeCurrentlyReadingBooks(
                books = emptyList(),
                providerShelves = HomeShelfData(),
                downloadedLocalBooks = listOf(completedDownload),
                usesLocalBooksAsHome = true
            )
        )
    }

    @Test
    fun `local-books Home projects currently reading only when requested`() {
        val reading = seriesBook("downloaded-reading", 1.0, status = BookReadStatus.READING)
        val unread = seriesBook("downloaded-unread", 2.0, status = BookReadStatus.UNREAD)

        assertEquals(
            listOf(reading),
            localBooksScreenCurrentlyReadingBooks(
                books = listOf(reading, unread),
                showCurrentlyReading = true
            )
        )
        assertEquals(
            emptyList<BookSummary>(),
            localBooksScreenCurrentlyReadingBooks(
                books = listOf(reading, unread),
                showCurrentlyReading = false
            )
        )
    }

    @Test
    fun `currently reading breaks equal timestamps consistently regardless of input order`() {
        val first = seriesBook("book-a", 1.0, status = BookReadStatus.READING)
            .copy(lastReadAtMillis = 1_000L)
        val second = seriesBook("book-b", 2.0, status = BookReadStatus.READING)
            .copy(lastReadAtMillis = 1_000L)
        val undatedA = seriesBook("book-c", 3.0, status = BookReadStatus.READING)
        val undatedB = seriesBook("book-d", 4.0, status = BookReadStatus.READING)
        val expected = listOf(first, second, undatedA, undatedB)

        assertEquals(expected, currentlyReadingBooks(expected, limit = null))
        assertEquals(expected, currentlyReadingBooks(expected.reversed(), limit = null))
        assertEquals(expected, sortCurrentlyReadingBooks(expected.reversed()))
    }

    @Test
    fun `local-books Home shows the full currently-reading shelf`() {
        val previewLimit = 8
        val books = (0..previewLimit).map { index ->
            seriesBook("reading-$index", index.toDouble(), status = BookReadStatus.READING)
        }

        assertEquals(books, homeCurrentlyReadingShelfBooks(books, usesLocalBooksAsHome = true))
        assertEquals(
            books.take(previewLimit),
            homeCurrentlyReadingShelfBooks(books, usesLocalBooksAsHome = false)
        )
    }

    @Test
    fun `currently reading uses established tie order only when timestamps match`() {
        val first = seriesBook("book-z", 1.0, status = BookReadStatus.READING)
            .copy(lastReadAtMillis = 1_000L, currentlyReadingTieOrder = 0)
        val second = seriesBook("book-a", 2.0, status = BookReadStatus.READING)
            .copy(lastReadAtMillis = 1_000L, currentlyReadingTieOrder = 1)
        assertEquals(listOf(first, second), currentlyReadingBooks(listOf(second, first), limit = null))
        val newer = second.copy(lastReadAtMillis = 1_001L)
        assertEquals(listOf(newer, first), currentlyReadingBooks(listOf(first, newer), limit = null))
    }

    @Test
    fun `BookOrbit recently added series uses import sequence instead of configurable file date`() {
        val earlyImportedSeries = listOf(
            seriesBook("100", 1.0, addedAt = 5_000L),
            seriesBook("200", 2.0, addedAt = 6_000L)
        ).map { it.copy(seriesId = "series-old", seriesName = "Older series") }
        val laterImportedSeries = listOf(
            seriesBook("900", 1.0, addedAt = 100L)
        ).map { it.copy(seriesId = "series-new", seriesName = "Newer series") }
        val books = earlyImportedSeries + laterImportedSeries
        val serverSeries = listOf(
            SeriesSummary(id = "series-old", name = "Older series", lastAddedAtMillis = 6_000L),
            SeriesSummary(id = "series-new", name = "Newer series", lastAddedAtMillis = 100L)
        )

        assertEquals(
            listOf("series-new", "series-old"),
            homeSeriesSummaries(
                books = books,
                useUpdatedAt = false,
                preferBookOrbitImportSequence = true
            ).map { it.id }
        )
        assertEquals(
            listOf("series-new", "series-old"),
            homeSeriesPreview(
                series = serverSeries,
                books = books,
                limit = Int.MAX_VALUE,
                preferBookOrbitImportSequence = true
            ).map { it.id }
        )
    }

    @Test
    fun `later BookOrbit volume does not promote an old series`() {
        val oldSeries = listOf(
            seriesBook("100", 1.0, addedAt = 100L),
            seriesBook("1200", 2.0, addedAt = 3_000L)
        ).map { it.copy(seriesId = "series-old", seriesName = "Old series") }
        val newSeries = listOf(
            seriesBook("900", 1.0, addedAt = 2_000L)
        ).map { it.copy(seriesId = "series-new", seriesName = "New series") }

        assertEquals(
            listOf("series-new", "series-old"),
            homeSeriesSummaries(
                books = oldSeries + newSeries,
                useUpdatedAt = false,
                preferBookOrbitImportSequence = true
            ).map { it.id }
        )
    }

    @Test
    fun `authoritative series absent from selected library stays excluded`() {
        val selectedLibraryBook = seriesBook("900", 1.0, addedAt = 100L).copy(
            libraryId = "selected-library",
            seriesId = "series-selected",
            seriesName = "Selected series"
        )
        val serverSeries = listOf(
            SeriesSummary(id = "series-selected", name = "Selected series", lastAddedAtMillis = 100L),
            SeriesSummary(id = "series-other", name = "Other library series", lastAddedAtMillis = 5_000L)
        )

        assertEquals(
            listOf("series-selected"),
            homeSeriesPreview(
                series = serverSeries,
                books = listOf(selectedLibraryBook),
                limit = Int.MAX_VALUE,
                preferBookOrbitImportSequence = true
            ).map { it.id }
        )
    }

    @Test
    fun `nonnumeric book IDs retain timestamp fallback and updated series remains timestamp ordered`() {
        val older = seriesBook("old-book", 1.0, addedAt = 100L).copy(
            seriesId = "old-series",
            seriesName = "Old series",
            updatedAtMillis = 5_000L
        )
        val newer = seriesBook("new-book", 1.0, addedAt = 200L).copy(
            seriesId = "new-series",
            seriesName = "New series",
            updatedAtMillis = 1_000L
        )

        assertEquals(
            listOf("new-series", "old-series"),
            homeSeriesSummaries(
                books = listOf(older, newer),
                useUpdatedAt = false,
                preferBookOrbitImportSequence = true
            ).map { it.id }
        )
        assertEquals(
            listOf("old-series", "new-series"),
            homeSeriesSummaries(
                books = listOf(older, newer),
                useUpdatedAt = true,
                preferBookOrbitImportSequence = true
            ).map { it.id }
        )
    }

    @Test
    fun `home section library scope uses all libraries only for server-wide surfaces`() {
        val libraries = listOf(
            LibrarySummary("library-a", "Library A"),
            LibrarySummary("library-b", "Library B")
        )

        assertEquals(
            listOf("library-a", "library-b"),
            homeSectionLibraryIds(serverWide = true, libraries = libraries, selectedLibraryId = "library-a")
        )
        assertEquals(
            listOf("library-b"),
            homeSectionLibraryIds(serverWide = false, libraries = libraries, selectedLibraryId = "library-b")
        )
        assertTrue(homeSectionLibraryIds(serverWide = false, libraries = libraries, selectedLibraryId = null).isEmpty())
    }

    @Test
    fun `provider hidden sections remain hidden in the feed projection`() {
        val hidden = setOf(
            HomeSection.WANT_TO_READ,
            HomeSection.RECENTLY_ADDED_BOOKS,
            HomeSection.RECENTLY_RELEASED_BOOKS,
            HomeSection.RECENTLY_READ
        )
        val shelves = HomeShelfData(hiddenSections = hidden)

        assertEquals(hidden, shelves.hiddenSections)
        assertFalse(HomeSection.CURRENTLY_READING in shelves.hiddenSections)
        assertFalse(HomeSection.ON_DECK in shelves.hiddenSections)
    }

    @Test
    fun `see all uses provider shelf data when catalog is deferred`() {
        val current = BookSummary("library-a", "book-1", "file-1", "Current")
        val state = BrowserState(
            serverUrl = "https://example.test",
            libraries = listOf(LibrarySummary("library-a", "Library A")),
            selectedLibraryId = "library-a",
            books = emptyList(),
            homeBooks = emptyList(),
            homeShelves = HomeShelfData(
                booksBySection = mapOf(HomeSection.CURRENTLY_READING to listOf(current)),
                isServerProvided = true,
                deferInitialCatalogLoad = true
            )
        )

        assertEquals(
            listOf("book-1"),
            homeSectionSourceBooks(state, HomeSection.CURRENTLY_READING, serverWide = false).map { it.id }
        )
    }

    @Test
    fun `local currently reading see all uses downloaded books`() {
        val downloadedReading = BookSummary("local-library", "downloaded-reading", "file-1", "Reading")
            .copy(localPath = "/local/book.epub", progressPercent = 7.5f, lastReadAtMillis = 1_234L)
        val state = BrowserState(
            serverUrl = "library-source://local",
            libraries = emptyList(),
            selectedLibraryId = null,
            books = emptyList(),
            homeBooks = emptyList()
        )

        assertEquals(
            listOf("downloaded-reading"),
            homeSectionSourceBooks(
                state = state,
                section = HomeSection.CURRENTLY_READING,
                serverWide = true,
                downloadedLocalBooks = listOf(downloadedReading),
                usesLocalBooksAsHome = true
            ).map { it.id }
        )
    }

    @Test
    fun `partial currently reading shelf stays library scoped and preserves fallback sections`() {
        val currentA = BookSummary("library-a", "reading-a", "file-a", "Server A")
        val currentB = BookSummary("library-b", "reading-b", "file-b", "Server B")
        val wantToRead = seriesBook("want-to-read", 1.0, status = BookReadStatus.WANT_TO_READ)
            .copy(libraryId = "library-b")
        val state = BrowserState(
            serverUrl = "https://example.test",
            libraries = listOf(LibrarySummary("library-a", "A"), LibrarySummary("library-b", "B")),
            selectedLibraryId = "library-b",
            books = listOf(wantToRead),
            homeBooks = listOf(wantToRead),
            homeShelves = HomeShelfData(
                booksBySection = mapOf(HomeSection.CURRENTLY_READING to listOf(currentA, currentB)),
                isAggregatedAcrossLibraries = true
            )
        )

        assertEquals(
            listOf("reading-a", "reading-b"),
            homeSectionSourceBooks(state, HomeSection.CURRENTLY_READING, serverWide = true).map { it.id }
        )
        assertEquals(
            listOf("reading-b"),
            homeSectionSourceBooks(state, HomeSection.CURRENTLY_READING, serverWide = false).map { it.id }
        )
        assertEquals(listOf(wantToRead), aggregateHomeReadingShelf(state, HomeSection.WANT_TO_READ, localOnDeckEnabled = true))
    }

    @Test
    fun `On Deck see all reconciles stale shelf entries against current catalog status`() {
        val provider = seriesBook("stale", 1.0, status = BookReadStatus.UNREAD)
        val selectedLibraryReading = provider.copy(readStatus = BookReadStatus.READING)
        val serverWideCompleted = provider.copy(readStatus = BookReadStatus.READ, isRead = true)
        val state = BrowserState(
            serverUrl = "https://example.test",
            libraries = listOf(LibrarySummary("lib-1", "Library")),
            selectedLibraryId = "lib-1",
            books = listOf(selectedLibraryReading),
            homeBooks = listOf(serverWideCompleted),
            homeShelves = HomeShelfData(
                booksBySection = mapOf(HomeSection.ON_DECK to listOf(provider)),
                isServerProvided = true
            )
        )
        val providerBooks = homeSectionSourceBooks(state, HomeSection.ON_DECK, serverWide = false)

        assertTrue(
            visibleProviderOnDeckBooks(
                providerBooks = providerBooks,
                currentBooks = homeSectionCurrentStatusBooks(state, serverWide = false)
            ).isEmpty()
        )
        assertTrue(
            visibleProviderOnDeckBooks(
                providerBooks = providerBooks,
                currentBooks = homeSectionCurrentStatusBooks(state, serverWide = true)
            ).isEmpty()
        )
    }

    @Test
    fun `aggregate Home reading shelves keep provider order and honor hidden sections`() {
        val first = BookSummary("lib-1", "one", "file-1", "First")
        val second = BookSummary("lib-2", "two", "file-2", "Second")
        val state = BrowserState(
            serverUrl = "https://example.test",
            libraries = listOf(LibrarySummary("lib-1", "One"), LibrarySummary("lib-2", "Two")),
            selectedLibraryId = "lib-1",
            books = listOf(first),
            homeShelves = HomeShelfData(
                booksBySection = mapOf(HomeSection.ON_DECK to listOf(second, first),
                    HomeSection.WANT_TO_READ to listOf(first, second)),
                isServerProvided = true,
                isAggregatedAcrossLibraries = true
            )
        )
        assertEquals(listOf(second, first), aggregateHomeReadingShelf(state, HomeSection.ON_DECK, true))
        assertEquals(listOf(first, second), aggregateHomeReadingShelf(state, HomeSection.WANT_TO_READ, true))
        val hidden = state.copy(homeShelves = state.homeShelves.copy(hiddenSections = setOf(HomeSection.ON_DECK)))
        assertTrue(aggregateHomeReadingShelf(hidden, HomeSection.ON_DECK, true).isEmpty())
    }

    @Test
    fun `library recommended feed filters every shelf to the selected library`() {
        val books = listOf(
            BookSummary("library-one", "book-1", "file-1", "One"),
            BookSummary("library-two", "book-2", "file-2", "Two"),
            BookSummary("manga", "book-3", "file-3", "Manga")
        )

        assertEquals(listOf("book-1"), homeFeedBooks(books, "library-one").map { it.id })
        assertEquals(books.map { it.id }, homeFeedBooks(books, null).map { it.id })
    }

    @Test
    fun `library recommended filters server shelves and resolves local books to catalog libraries`() {
        val libraryBook = BookSummary("library-one", "book-1", "file-1", "One", seriesName = "Saga")
        val otherBook = BookSummary("library-two", "book-2", "file-2", "Two", seriesName = "Other")
        val shelves = HomeShelfData(
            booksBySection = mapOf(HomeSection.CURRENTLY_READING to listOf(libraryBook, otherBook)),
            seriesBySection = mapOf(HomeSection.RECENTLY_ADDED_SERIES to listOf(libraryBook, otherBook)),
            isServerProvided = true,
            isAggregatedAcrossLibraries = true
        )
        val localBook = BookSummary("", "book-1", "file-1", "One", localPath = "/books/one.epub")

        val filtered = homeFeedShelves(shelves, "library-one")
        assertEquals(listOf("book-1"), filtered.booksBySection[HomeSection.CURRENTLY_READING]?.map { it.id })
        assertEquals(listOf("book-1"), filtered.seriesBySection[HomeSection.RECENTLY_ADDED_SERIES]?.map { it.id })
        assertEquals(
            listOf("book-1"),
            homeLocalBooksPreview(listOf(libraryBook), listOf(localBook), "library-one").map { it.id }
        )
    }

    @Test
    fun `komga home payload exposes format and page progress when media files are omitted`() {
        val projection = komgaBookProjection(
            JSONObject(
                """
                {
                  "id": "book-1",
                  "libraryId": "library-1",
                  "metadata": {"title": "Book"},
                  "media": {"mediaType": "application/pdf", "pagesCount": 40},
                  "readProgress": {"page": 10, "completed": false}
                }
                """.trimIndent()
            )
        )

        assertEquals("pdf", projection.format)
        assertEquals(MediaKind.PDF, projection.mediaKind)
        assertEquals(listOf("PDF"), projection.availableFormats)
        assertEquals(25f, projection.readState.progressPercent)
    }

    @Test
    fun `recently read see all keeps every page in the complete projection`() = runBlocking {
        val books = (1..3).map { index ->
            seriesBook("recent-page-$index", index.toDouble(), status = BookReadStatus.READ, isRead = true)
        }
        val pages = mapOf(
            0 to LibraryBooksPage(items = books.take(2), total = 3, page = 0, size = 2),
            1 to LibraryBooksPage(items = books.drop(2), total = 3, page = 1, size = 2)
        )

        val loaded = loadCompleteRecentBooks(listOf("library-1"), HomeSection.RECENTLY_READ) { _, _, page ->
            pages[page] ?: LibraryBooksPage(page = page, size = 2)
        }

        assertEquals(books, loaded)
    }

    @Test
    fun `komga image library resolves an existing downloaded file before book fallback`() {
        val downloaded = File.createTempFile("komga-image-library", ".epub")
        try {
            val record = DownloadRecord(
                serverUrl = "https://komga.test",
                fileId = "file-1",
                bookId = "book-1",
                title = "Book",
                localPath = downloaded.absolutePath,
                mediaKind = MediaKind.EPUB
            )

            assertEquals(downloaded.absolutePath, komgaDownloadedEpubFile(record, null)?.absolutePath)
        } finally {
            downloaded.delete()
        }
    }

    @Test
    fun `komga local reader book uses the verified local file before remote detail`() {
        val downloaded = File.createTempFile("komga-reader", ".epub")
        try {
            val book = BookSummary(
                libraryId = "library-1",
                id = "book-1",
                fileId = "file-1",
                title = "Book",
                filename = "book.epub",
                format = "application/epub+zip",
                mediaKind = MediaKind.EPUB
            )
            val record = DownloadRecord(
                serverUrl = "https://komga.test",
                fileId = "file-1",
                bookId = "book-1",
                title = "Book",
                localPath = downloaded.absolutePath,
                mediaKind = MediaKind.EPUB,
                status = DownloadRecordStatus.COMPLETE
            )

            assertEquals(downloaded.absolutePath, komgaLocalReaderBook(book, record)?.localPath)
        } finally {
            downloaded.delete()
        }
    }

    @Test
    fun `komga offline browser exposes downloaded books without a library snapshot`() {
        val book = BookSummary(
            libraryId = "",
            id = "book-1",
            fileId = "file-1",
            title = "Downloaded Book",
            localPath = "/downloads/book.epub",
            mediaKind = MediaKind.EPUB
        )

        val state = komgaOfflineBrowserState("https://komga.test", listOf(book))

        assertEquals(listOf(book), state?.books)
        assertTrue(state?.libraries?.isEmpty() == true)
        assertTrue(state?.isCatalogComplete == true)
    }

    @Test
    fun `komga cached catalog keeps server books and downloaded local overlays`() {
        val cached = BookSummary("library-1", "book-1", "file-1", "Cached book", seriesId = "series-1", seriesName = "Saga")
        val local = cached.copy(libraryId = "", localPath = "/downloads/book.epub")

        val merged = komgaMergeDownloadedBooks(listOf(cached), listOf(local))

        assertEquals(1, merged.size)
        assertEquals("/downloads/book.epub", merged.single().localPath)
        assertEquals("library-1", merged.single().libraryId)
    }

    @Test
    fun `komga cached catalog derives series and series detail from cached books`() {
        val books = listOf(
            BookSummary("library-1", "book-1", "file-1", "One", seriesId = "series-1", seriesName = "Saga", seriesIndex = 1.0),
            BookSummary("library-1", "book-2", "file-2", "Two", seriesId = "series-1", seriesName = "Saga", seriesIndex = 2.0)
        )

        val catalog = komgaCachedSeriesCatalogFromBooks(books, SeriesCatalogFilter(), page = 0)
        val detail = komgaCachedSeriesDetailFromBooks(books, "series-1")

        assertEquals(1, catalog.total)
        assertEquals("series-1", catalog.items.single().id)
        assertEquals(listOf("book-1", "book-2"), detail?.books?.map { it.id })
    }

    @Test
    fun `komga epub progress uses progression only when a locator is available`() {
        assertEquals(
            "https://komga.test/api/v1/books/book-1/progression",
            komgaProgressEndpoint("https://komga.test", "book-1", hasLocator = true)
        )
        assertEquals(
            "https://komga.test/api/v1/books/book-1/read-progress",
            komgaProgressEndpoint("https://komga.test", "book-1", hasLocator = false)
        )
    }

    @Test
    fun `komga catalog read progress preserves completed series books`() {
        val completed = komgaReadState(JSONObject("{\"completed\":true,\"page\":12}"))
        val inProgress = komgaReadState(JSONObject("{\"completed\":false,\"page\":3}"))
        val unread = komgaReadState(null)

        assertEquals(BookReadStatus.READ, completed.status)
        assertTrue(completed.isRead)
        assertEquals(BookReadStatus.READING, inProgress.status)
        assertFalse(inProgress.isRead)
        assertEquals(BookReadStatus.UNREAD, unread.status)
        assertFalse(unread.isRead)
    }

    @Test
    fun `komga reader progress hydrates server page over stale cached progress`() {
        val cached = BookSummary(
            "library-1", "book-1", "file-1", "Book",
            mediaKind = MediaKind.PDF,
            progressPageIndex = 0,
            progressLabel = "Page 1"
        )

        val hydrated = komgaReaderProgressBook(
            cached,
            "{\"page\":9,\"completed\":false,\"readDate\":\"2026-10-04T12:00:00Z\"}"
        )

        assertEquals(8, hydrated.progressPageIndex)
        assertEquals("Page 9", hydrated.progressLabel)
        assertEquals(BookReadStatus.READING, hydrated.readStatus)
        assertFalse(hydrated.isRead)
        assertEquals(1_791_115_200_000L, hydrated.lastReadAtMillis)
        assertEquals(8, komgaReaderPageIndex(hydrated))
    }

    @Test
    fun `komga epub progression keeps the server Readium locator`() {
        val locator = komgaProgressionLocatorJson(
            "{\"locator\":{\"href\":\"chapter.xhtml\",\"type\":\"application/xhtml+xml\",\"locations\":{\"progression\":0.6}}}"
        )

        val parsed = JSONObject(requireNotNull(locator))
        assertEquals("chapter.xhtml", parsed.getString("href"))
        assertEquals(0.6, parsed.getJSONObject("locations").getDouble("progression"), 0.001)
    }

    @Test
    fun `recent home sections use server sort filters`() {
        assertEquals(BookSortOption.ADDED, HomeSection.RECENTLY_ADDED_BOOKS.recentBooksFilter().sort)
        assertEquals("Recently released books", HomeSection.RECENTLY_RELEASED_BOOKS.title)
        assertEquals(BookSortOption.UPDATED, HomeSection.RECENTLY_UPDATED_SERIES.recentBooksFilter().sort)
        assertEquals(BookSortOption.LAST_READ, HomeSection.RECENTLY_READ.recentBooksFilter().sort)
        assertEquals(SortDirection.DESCENDING, HomeSection.RECENTLY_READ.recentBooksFilter().direction)
        assertEquals(SeriesSortOption.LAST_ADDED, SeriesCatalogFilter(sort = SeriesSortOption.LAST_ADDED).sort)
        assertEquals(SortDirection.DESCENDING, SeriesCatalogFilter(
            sort = SeriesSortOption.LAST_ADDED,
            direction = SortDirection.DESCENDING
        ).direction)
    }

    @Test
    fun `series catalog library filter applies after all libraries are loaded`() {
        val books = listOf(
            BookSummary("library-a", "book-a", "file-a", "A", seriesId = "series", seriesName = "Saga"),
            BookSummary("library-b", "book-b", "file-b", "B", seriesId = "series", seriesName = "Saga")
        )

        assertEquals(2, aggregateBooksToSeriesCatalog(filterBooksForSeriesCatalog(books, null)).items.single().bookCount)
        assertEquals(1, aggregateBooksToSeriesCatalog(filterBooksForSeriesCatalog(books, "library-a")).items.single().bookCount)
    }

    @Test
    fun `recent series summaries retain available formats for home cards`() {
        val summaries = homeSeriesSummaries(
            listOf(
                BookSummary("lib", "book-1", "file-1", "One", seriesId = "series", seriesName = "Saga", format = "pdf", addedAtMillis = 1L),
                BookSummary("lib", "book-2", "file-2", "Two", seriesId = "series", seriesName = "Saga", availableFormats = listOf("EPUB"), addedAtMillis = 2L)
            ),
            useUpdatedAt = false
        )

        assertEquals(listOf("EPUB", "PDF"), summaries.single().availableFormats)
    }

    @Test
    fun `recent series shelf items preserve enriched formats through shelf projection`() {
        val items = homeSeriesShelfItems(
            series = listOf(SeriesSummary(id = "series", name = "Saga", coverUrl = "https://example.test/series/cover")),
            books = listOf(
                BookSummary("lib", "book-1", "file-1", "One", seriesId = "series", seriesName = "Saga", format = "pdf", addedAtMillis = 1L),
                BookSummary("lib", "book-2", "file-2", "Two", seriesId = "series", seriesName = "Saga", availableFormats = listOf("EPUB"), addedAtMillis = 2L)
            )
        )

        assertEquals(listOf("EPUB", "PDF"), items.single().second.availableFormats)
        assertEquals("https://example.test/series/cover", items.single().second.coverUrl)
    }

    @Test
    fun `series covers use the representative book library even in mixed library series`() {
        val books = listOf(
            BookSummary("epubs", "1", "f1", "One", seriesId = "s", seriesName = "Saga", addedAtMillis = 1L),
            BookSummary("audio", "2", "f2", "Two", seriesId = "s", seriesName = "Saga", addedAtMillis = 2L,
                coverAspectRatio = CoverAspectRatio.SQUARE),
            BookSummary("audio", "3", "f3", "Three", seriesId = "other", seriesName = "Other", addedAtMillis = 3L,
                coverAspectRatio = CoverAspectRatio.SQUARE)
        )
        val series = listOf(
            SeriesSummary("s", "Saga", coverBookId = "2"),
            SeriesSummary("other", "Other"),
            SeriesSummary("s", "Saga"),
            SeriesSummary("missing", "Missing")
        )

        assertEquals(
            listOf(CoverAspectRatio.SQUARE, CoverAspectRatio.SQUARE, CoverAspectRatio.PORTRAIT, CoverAspectRatio.PORTRAIT),
            enrichSeriesCoverAspects(series, books).map { it.coverAspectRatio }
        )
        assertEquals(
            CoverAspectRatio.SQUARE,
            homeSeriesShelfItems(series.take(1), books).single().second.coverAspectRatio
        )
        assertEquals(
            CoverAspectRatio.SQUARE,
            homeSeriesSummaries(books.filter { it.seriesId == "other" }, useUpdatedAt = false)
                .single().coverAspectRatio
        )
    }

    @Test
    fun `local format display keeps all formats and marks the downloaded format`() {
        val book = BookSummary(
            "lib", "book", "file", "Book",
            format = "application/pdf",
            mediaKind = MediaKind.PDF,
            localPath = "/books/book.pdf",
            availableFormats = listOf("EPUB", "PDF", "AUDIO")
        )

        assertEquals(listOf("EPUB", "PDF", "AUDIO"), bookAvailableFormatsForDisplay(book))
        assertEquals(listOf("PDF"), downloadedFormatLabels(book))
    }

    @Test
    fun `primary format is not marked when book has no downloaded file`() {
        val book = BookSummary(
            "lib", "book", "file", "Book",
            format = "EPUB",
            mediaKind = MediaKind.EPUB,
            availableFormats = listOf("EPUB", "PDF", "CBZ")
        )

        assertEquals(emptyList<String>(), downloadedFormatLabels(book))
    }

    @Test
    fun `multiple downloaded formats remain marked`() {
        val book = BookSummary(
            "lib", "book", "file", "Book",
            format = "EPUB",
            mediaKind = MediaKind.EPUB,
            availableFormats = listOf("EPUB", "PDF", "CBZ"),
            downloadedFormats = listOf("PDF", "CBZ")
        )

        assertEquals(listOf("PDF", "CBZ"), downloadedFormatLabels(book))
    }

    @Test
    fun `downloaded m4b marks audio instead of primary epub`() {
        val book = BookSummary(
            "lib", "book", "epub-file", "Book",
            format = "EPUB",
            mediaKind = MediaKind.EPUB,
            availableFormats = listOf("EPUB", "AUDIO")
        )
        val download = DownloadRecord(
            serverUrl = "https://example.test",
            fileId = "m4b-file",
            bookId = "book",
            title = "Book",
            localPath = "/books/book.m4b",
            mediaKind = MediaKind.AUDIO,
            mimeType = "audio/mp4"
        )

        val displayed = listOf(book).withCurrentDownloads(mapOf(download.fileId to download)).single()

        assertEquals(listOf("AUDIO"), displayed.downloadedFormats)
        assertEquals("epub-file", displayed.fileId)
        assertEquals(listOf("EPUB", "AUDIO"), bookAvailableFormatsForDisplay(displayed))
    }

    @Test
    fun `exact downloaded file metadata wins over same book fallback`() {
        val epub = BookSummary("lib", "book", "epub-file", "Book", format = "EPUB", mediaKind = MediaKind.EPUB)
        val audio = BookSummary("lib", "book", "m4b-file", "Book", format = "M4B", mediaKind = MediaKind.AUDIO)
        val record = DownloadRecord(
            serverUrl = "https://example.test",
            fileId = "m4b-file",
            bookId = "book",
            title = "Book",
            localPath = "/books/book.m4b",
            mediaKind = MediaKind.AUDIO,
            mimeType = "audio/mp4"
        )

        assertEquals(audio, selectLocalBookMetadata(listOf(epub, audio), record))
        assertEquals("AUDIO", normalizedDownloadedFormat("audio/mp4", MediaKind.AUDIO, "/books/book.m4b"))
    }

    @Test
    fun `local download record identity wins over mismatched same-file catalog metadata`() {
        val metadata = BookSummary(
            "lib", "book-1091", "file-1090", "Action Comics 1090",
            format = "CBZ", mediaKind = MediaKind.COMIC
        )
        val record = DownloadRecord(
            serverUrl = "https://example.test",
            fileId = "file-1090",
            bookId = "book-1090",
            title = "Action Comics 1090",
            localPath = "/books/action-comics-1090.cbz",
            mediaKind = MediaKind.COMIC,
            mimeType = "application/vnd.comicbook+zip"
        )

        val selected = selectLocalBookMetadata(listOf(metadata), record)

        assertEquals("book-1090", selected?.id)
        assertEquals("file-1090", selected?.fileId)
    }

    @Test
    fun `series aggregation carries downloaded formats from member books`() {
        val series = aggregateBooksToSeriesCatalog(
            listOf(
                BookSummary(
                    "lib", "book", "file", "Book",
                    seriesId = "series", seriesName = "Saga",
                    format = "EPUB", mediaKind = MediaKind.EPUB,
                    availableFormats = listOf("EPUB", "AUDIO"),
                    downloadedFormats = listOf("AUDIO")
                )
            )
        ).items.single()

        assertEquals(listOf("EPUB", "AUDIO"), series.availableFormats)
        assertEquals(listOf("AUDIO"), series.downloadedFormats)
    }

    @Test
    fun `series aggregation does not mark primary format without downloaded members`() {
        val series = aggregateBooksToSeriesCatalog(
            listOf(
                BookSummary(
                    "lib", "book", "file", "Book",
                    seriesId = "series", seriesName = "Saga",
                    format = "EPUB", mediaKind = MediaKind.EPUB,
                    availableFormats = listOf("EPUB", "PDF", "CBZ")
                )
            )
        ).items.single()

        assertEquals(emptyList<String>(), series.downloadedFormats)
    }

    @Test
    fun `currently reading includes explicit reading states and active legacy progress`() {
        val reading = seriesBook("book-reading", index = 1.0, status = BookReadStatus.READING)
            .copy(lastReadAtMillis = 200L)
        val rereading = seriesBook("book-rereading", index = 2.0, status = BookReadStatus.REREADING)
            .copy(lastReadAtMillis = 300L)
        val misleadingProgress = seriesBook("book-unread", index = 3.0, status = BookReadStatus.UNREAD)
            .copy(progressPercent = 42f, lastReadAtMillis = 400L)
        val legacyNoStatus = seriesBook("book-legacy", index = 4.0)
            .copy(progressPercent = 55f, lastReadAtMillis = 500L)

        assertEquals(
            listOf(legacyNoStatus, rereading, reading),
            currentlyReadingBooks(listOf(misleadingProgress, reading, legacyNoStatus, rereading))
        )
    }

    @Test
    fun `library series count waits for all books before deriving a partial total`() {
        assertEquals(null, librarySeriesCount(100, 50, null, 12))
        assertEquals(18, librarySeriesCount(100, 100, null, 18))
        assertEquals(24, librarySeriesCount(100, 50, 24, 12))
    }

    @Test
    fun `on deck selects the next unread book after a series has been read`() {
        val read = seriesBook("book-1", index = 1.0, status = BookReadStatus.READ, isRead = true)
        val next = seriesBook("book-2", index = 2.0, status = BookReadStatus.WANT_TO_READ)
        val later = seriesBook("book-3", index = 3.0, status = BookReadStatus.UNREAD)

        assertEquals(listOf(next), onDeckBooks(listOf(later, next, read)))
    }

    @Test
    fun `on deck omits unstarted standalone and currently reading books`() {
        val unstartedFirst = seriesBook("unstarted-1", index = 1.0, status = BookReadStatus.UNREAD)
        val unstartedSecond = seriesBook("unstarted-2", index = 2.0, status = BookReadStatus.ON_HOLD)
        val read = seriesBook("started-1", index = 1.0, status = BookReadStatus.READ, isRead = true)
            .copy(seriesId = "series-2", seriesName = "Started Saga")
        val reading = seriesBook("started-2", index = 2.0, status = BookReadStatus.READING)
            .copy(seriesId = "series-2", seriesName = "Started Saga")
        val standalone = seriesBook("standalone", index = 1.0, status = BookReadStatus.ON_HOLD)
            .copy(seriesId = null, seriesName = null)

        assertEquals(
            emptyList<BookSummary>(),
            onDeckBooks(listOf(unstartedSecond, standalone, reading, unstartedFirst, read))
        )
    }

    @Test
    fun `want to read includes only the matching server state`() {
        val older = seriesBook("book-1", index = 1.0, status = BookReadStatus.WANT_TO_READ)
            .copy(updatedAtMillis = 100L)
        val newer = seriesBook("book-2", index = 2.0, status = BookReadStatus.WANT_TO_READ)
            .copy(updatedAtMillis = 200L)
        val abandoned = seriesBook("book-3", index = 3.0, status = BookReadStatus.ABANDONED)

        assertEquals(listOf(newer, older), wantToReadBooks(listOf(older, abandoned, newer)))
    }

    @Test
    fun `home reading shelves expose eight-item previews and complete projections`() {
        val books = (1..10).map { index ->
            seriesBook("reading-$index", index.toDouble(), status = BookReadStatus.READING)
                .copy(lastReadAtMillis = index.toLong())
        }

        assertEquals(8, currentlyReadingBooks(books).size)
        assertEquals(10, currentlyReadingBooks(books, limit = null).size)
    }

    @Test
    fun `home want-to-read preview keeps ordering while full projection remains available`() {
        val books = (1..10).map { index ->
            seriesBook("want-$index", index.toDouble(), status = BookReadStatus.WANT_TO_READ)
                .copy(updatedAtMillis = index.toLong())
        }

        assertEquals(
            wantToReadBooks(books, limit = null).take(8),
            wantToReadBooks(books)
        )
        assertEquals(10, wantToReadBooks(books, limit = null).size)
    }

    @Test
    fun `recent book and series previews expose eight items with complete projections`() {
        val books = (1..10).map { index ->
            seriesBook("recent-$index", index.toDouble(), status = BookReadStatus.READ, isRead = true)
                .copy(
                    seriesId = "series-$index",
                    seriesName = "Series $index",
                    addedAtMillis = index.toLong(),
                    updatedAtMillis = index.toLong()
                )
        }

        assertEquals(8, recentlyReadBooks(books).size)
        assertEquals(10, recentlyReadBooks(books, limit = null).size)
        assertEquals(8, recentSeries(books, useUpdatedAt = false).size)
        assertEquals(10, recentSeries(books, useUpdatedAt = false, limit = null).size)
        assertEquals(10, homeSeriesSummaries(books, useUpdatedAt = true).size)
    }

    @Test
    fun `authoritative home series preview uses series recency and identity`() {
        val newestBookIsOlderSeries = SeriesSummary(
            id = "series-a",
            name = "Series A",
            coverUrl = "https://example.test/a.jpg",
            lastAddedAtMillis = 100L
        )
        val newestSeries = SeriesSummary(
            id = "series-b",
            name = "Series B",
            coverUrl = "https://example.test/b.jpg",
            lastAddedAtMillis = 200L
        )
        val duplicate = newestSeries.copy(name = "Duplicate label", lastAddedAtMillis = 50L)

        assertEquals(
            listOf("series-b", "series-a"),
            homeSeriesPreview(listOf(newestBookIsOlderSeries, duplicate, newestSeries)).map { it.id }
        )
        assertEquals("Series B", homeSeriesPreview(listOf(duplicate, newestSeries)).first().name)
        assertEquals("https://example.test/b.jpg", homeSeriesPreview(listOf(newestSeries)).first().coverUrl)
    }

    @Test
    fun `authoritative home series preview keeps complete results beyond eight`() {
        val series = (1..10).map { index ->
            SeriesSummary(id = "series-$index", name = "Series $index", lastAddedAtMillis = index.toLong())
        }

        assertEquals(8, homeSeriesPreview(series).size)
        assertEquals(10, homeSeriesPreview(series, limit = Int.MAX_VALUE).size)
        assertEquals(listOf("series-10", "series-9"), homeSeriesPreview(series).take(2).map { it.id })
    }

    @Test
    fun `home recently added series uses first book addition rather than latest book addition`() {
        val oldSeriesBooks = listOf(
            seriesBook("old-1", 1.0, addedAt = 100L),
            seriesBook("old-2", 2.0, addedAt = 1_000L)
        ).map { it.copy(seriesId = "old-series", seriesName = "Old Saga") }
        val newSeriesBooks = listOf(
            seriesBook("new-1", 1.0, addedAt = 2_000L),
            seriesBook("new-2", 2.0, addedAt = 2_100L)
        ).map { it.copy(seriesId = "new-series", seriesName = "New Saga") }
        val serverSeries = listOf(
            SeriesSummary(id = "old-series", name = "Old Saga", lastAddedAtMillis = 1_000L),
            SeriesSummary(id = "new-series", name = "New Saga", lastAddedAtMillis = 2_100L)
        )

        assertEquals(
            listOf("new-series", "old-series"),
            homeSeriesPreview(serverSeries, books = oldSeriesBooks + newSeriesBooks, limit = Int.MAX_VALUE)
                .map { it.id }
        )

        assertEquals(
            listOf("new-index-id", "old-index-id"),
            homeSeriesPreview(
                listOf(
                    SeriesSummary(id = "new-index-id", name = "New Saga", lastAddedAtMillis = 2_100L),
                    SeriesSummary(id = "old-index-id", name = "Old Saga", lastAddedAtMillis = 1_000L)
                ),
                books = oldSeriesBooks + newSeriesBooks,
                limit = Int.MAX_VALUE
            ).map { it.id }
        )
        assertEquals(
            listOf("new-series", "old-series"),
            homeSeriesSummaries(oldSeriesBooks + newSeriesBooks, useUpdatedAt = false).map { it.id }
        )
    }

    @Test
    fun `recently read includes read and skimmed states only`() {
        val read = seriesBook("book-read", index = 1.0, status = BookReadStatus.READ, isRead = true)
            .copy(lastReadAtMillis = 300L)
        val skimmed = seriesBook("book-skimmed", index = 2.0, status = BookReadStatus.SKIMMED, isRead = true)
            .copy(lastReadAtMillis = 400L)
        val misleadingLegacyRead = seriesBook("book-legacy", index = 3.0, isRead = true)
            .copy(lastReadAtMillis = 500L)
        val abandoned = seriesBook("book-abandoned", index = 4.0, status = BookReadStatus.ABANDONED)

        assertEquals(
            listOf(skimmed, read),
            recentlyReadBooks(listOf(read, misleadingLegacyRead, abandoned, skimmed))
        )
    }

    @Test
    fun `unmapped states do not enter any reading state shelf`() {
        val excluded = listOf(
            BookReadStatus.UNREAD,
            BookReadStatus.ABANDONED
        ).mapIndexed { index, status ->
            seriesBook("excluded-$index", index.toDouble(), status = status)
        } + seriesBook("unknown", 3.0)

        assertEquals(emptyList<BookSummary>(), currentlyReadingBooks(excluded))
        assertEquals(emptyList<BookSummary>(), wantToReadBooks(excluded))
        assertEquals(emptyList<BookSummary>(), onDeckBooks(excluded))
        assertEquals(emptyList<BookSummary>(), recentlyReadBooks(excluded))
    }

    @Test
    fun `recent series keeps one representative ordered by activity`() {
        val older = seriesBook("book-1", index = 1.0, addedAt = 100L)
        val newer = seriesBook("book-2", index = 2.0, addedAt = 200L)

        assertEquals(listOf("Orbit Saga" to newer), recentSeries(listOf(older, newer), useUpdatedAt = false))
    }

    @Test
    fun `local shelf aggregates or scopes downloads and applies its limit`() {
        val alpha = seriesBook("alpha", index = 1.0).copy(title = "Alpha", localPath = "/local/alpha.epub")
        val duplicateAlpha = alpha.copy(fileId = "duplicate-file")
        val beta = seriesBook("beta", index = 2.0).copy(
            libraryId = "lib-2",
            title = "Beta",
            localPath = "/local/beta.epub"
        )
        val remote = seriesBook("remote", index = 3.0).copy(title = "Remote")

        assertEquals(
            listOf("alpha", "beta"),
            localBooksShelf(listOf(beta, remote, duplicateAlpha, alpha)).map { it.id }
        )
        assertEquals(listOf("alpha"), localBooksShelf(listOf(beta, alpha), libraryId = "lib-1").map { it.id })
        assertEquals(listOf("alpha"), localBooksShelf(listOf(beta, alpha), limit = 1).map { it.id })
    }

    @Test
    fun `home local shelf prefers all downloaded books over the catalog home subset`() {
        val currentlyReading = seriesBook("reading", index = 1.0, status = BookReadStatus.READING)
            .copy(title = "Reading", localPath = "/local/reading.epub")
        val unread = seriesBook("unread", index = 2.0, status = BookReadStatus.UNREAD)
            .copy(title = "Unread", localPath = "/local/unread.epub")
        val finished = seriesBook("finished", index = 3.0, status = BookReadStatus.READ, isRead = true)
            .copy(title = "Finished", localPath = "/local/finished.epub")
        val onHold = seriesBook("on-hold", index = 4.0, status = BookReadStatus.ON_HOLD)
            .copy(title = "On hold", localPath = "/local/on-hold.epub")

        assertEquals(
            listOf("finished", "on-hold", "reading", "unread"),
            homeLocalBooksPreview(
                catalogHomeBooks = listOf(currentlyReading),
                downloadedBooks = listOf(onHold, unread, currentlyReading, finished)
            ).map { it.id }
        )
    }

    @Test
    fun `home local books preview caps cards to two adaptive rows`() {
        val books = (0 until 12).map { index ->
            seriesBook("grid-$index", index.toDouble())
        }

        assertEquals(books.take(4), homeLocalBooksGridPreview(books, 328.dp, 105.dp))
        assertEquals(books.take(8), homeLocalBooksGridPreview(books, 568.dp, 105.dp))
        assertEquals(books.take(2), homeLocalBooksGridPreview(books, 100.dp, 105.dp))
    }

    @Test
    fun `home local shelf enriches downloaded entries from active catalog books`() {
        val coverUrl = "https://catalog.example/covers/book-1.jpg"
        val catalogBook = BookSummary(
            libraryId = "opds-root",
            id = "book-1",
            fileId = "acquisition-1",
            title = "Catalog title",
            coverUrl = coverUrl
        )
        val localBook = BookSummary(
            libraryId = "",
            id = "book-1",
            fileId = "acquisition-1",
            title = "Local title",
            localPath = "/downloads/book-1.epub"
        )

        val result = homeLocalBooksPreview(
            catalogHomeBooks = listOf(catalogBook),
            downloadedBooks = listOf(localBook)
        ).single()

        assertEquals(coverUrl, result.coverUrl)
        assertEquals("Catalog title", result.title)
        assertEquals("/downloads/book-1.epub", result.localPath)
    }

    @Test
    fun `library download candidates are scoped to the selected library and skip missing file ids`() {
        val withFile = seriesBook("alpha", index = 1.0)
        val withoutFile = seriesBook("beta", index = 2.0).copy(fileId = null)
        val otherLibrary = seriesBook("gamma", index = 3.0).copy(libraryId = "lib-2")

        assertEquals(
            listOf("alpha"),
            booksDownloadableForLibrary(listOf(withFile, withoutFile, otherLibrary), "lib-1").map { it.id }
        )
        assertEquals(emptyList<BookSummary>(), booksDownloadableForLibrary(listOf(withFile), null))
    }

    @Test
    fun `series download candidates skip books without file ids`() {
        val withFile = seriesBook("alpha", index = 1.0)
        val withoutFile = seriesBook("beta", index = 2.0).copy(fileId = null)

        assertEquals(
            listOf("alpha"),
            booksDownloadableForSeries(listOf(withFile, withoutFile)).map { it.id }
        )
    }

    @Test
    fun `bulk selection deduplicates file ids and excludes completed files by default`() {
        val available = seriesBook("available", index = 1.0)
        val duplicate = available.copy(id = "duplicate", title = "Duplicate")
        val downloaded = seriesBook("downloaded", index = 2.0).copy(localPath = "/local/downloaded.epub")

        assertEquals(
            listOf("file-available"),
            defaultSeriesFileSelection(listOf(available, duplicate, downloaded)).toList()
        )
        assertEquals(
            listOf("available"),
            selectedSeriesFiles(
                listOf(available, duplicate, downloaded),
                setOf("file-available", "file-downloaded")
            ).map { it.id }
        )
    }

    @Test
    fun `bulk selection lists books with their available formats`() {
        val epub = seriesBook("book", index = 1.0).copy(format = "epub", filename = "book.epub")
        val pdf = epub.copy(
            id = "other-book",
            fileId = "file-pdf",
            format = "pdf",
            filename = "book.pdf"
        )

        val books = bulkDownloadBooks(listOf(pdf, epub))

        assertEquals(1, books.size)
        assertEquals(epub.title, books.single().title)
        assertEquals(listOf("epub", "pdf"), books.single().formats.map { it.label })
        assertEquals(
            listOf("book.epub", "book.pdf"),
            books.single().formats.flatMap { it.files }.mapNotNull { it.filename }
        )
    }

    @Test
    fun `selected bulk download candidates exclude unselected books`() {
        val first = seriesBook("first", index = 1.0)
        val second = seriesBook("second", index = 2.0)
        val secondFormat = second.copy(fileId = "file-second-pdf", format = "pdf")

        assertEquals(
            listOf("second", "second"),
            selectedBulkDownloadCandidates(
                listOf(first, second, secondFormat),
                listOf(second)
            ).map { it.id }
        )
    }

    @Test
    fun `series bulk downloads dispatch in ascending index order`() {
        val third = seriesBook("third", index = 3.0)
        val secondB = seriesBook("second-b", index = 2.0).copy(title = "Beta")
        val missing = seriesBook("missing", index = 4.0).copy(title = "Epilogue", seriesIndex = null)
        val first = seriesBook("first", index = 1.0)
        val secondA = seriesBook("second-a", index = 2.0).copy(title = "Alpha")

        assertEquals(
            listOf("first", "second-a", "second-b", "third", "missing"),
            seriesDownloadDispatchOrder(listOf(third, secondB, missing, first, secondA)).map { it.id }
        )
    }

    @Test
    fun `bulk download action hides when every file is current`() {
        val downloaded = seriesBook("downloaded", index = 1.0)
            .copy(localPath = "/local/downloaded.epub")
        val update = downloaded.copy(
            id = "update",
            fileId = "file-update",
            downloadedSourceUpdatedAtMillis = 100L,
            updatedAtMillis = 200L
        )

        assertFalse(hasSelectableBulkDownloads(listOf(downloaded)))
        assertTrue(hasSelectableBulkDownloads(listOf(update)))
    }

    @Test
    fun `series download action returns after local copies are deleted`() {
        val downloaded = seriesBook("downloaded", index = 1.0)
            .copy(localPath = "/local/downloaded.epub")

        val afterDelete = booksWithLocalFilePathOverrides(
            books = listOf(downloaded),
            localFilePathOverrides = mapOf("file-downloaded" to null)
        )

        assertTrue(hasSelectableBulkDownloads(afterDelete))
    }

    @Test
    fun `bulk local delete candidates use current overrides and deduplicate files`() {
        val stale = seriesBook("stale", index = 1.0)
        val duplicate = stale.copy(id = "duplicate")
        val alreadyLocal = seriesBook("local", index = 2.0)
            .copy(localPath = "/local/book.epub")
        val remoteOnly = seriesBook("remote", index = 3.0)

        assertEquals(
            listOf("file-stale", "file-local"),
            localCopiesForBulkAction(
                books = listOf(stale, duplicate, alreadyLocal, remoteOnly),
                localFilePathOverrides = mapOf("file-stale" to "/local/stale.epub")
            ).mapNotNull { it.fileId }
        )
    }

    @Test
    fun `collection download progress includes completed and active files`() {
        val progress = collectionDownloadProgress(
            fileIds = listOf("completed", "active"),
            downloadingFileIds = setOf("active"),
            progressByFileId = mapOf("active" to 0.5f),
            completedFileIds = setOf("completed")
        )

        assertEquals(1, progress?.activeCount)
        assertEquals(2, progress?.totalCount)
        assertEquals(0.75f, progress?.progress ?: 0f, 0.001f)
    }

    @Test
    fun `collection download progress is hidden without active files`() {
        assertEquals(
            null,
            collectionDownloadProgress(
                fileIds = listOf("completed"),
                downloadingFileIds = emptySet(),
                progressByFileId = emptyMap(),
                completedFileIds = setOf("completed")
            )
        )
    }

    private fun seriesBook(
        id: String,
        index: Double,
        status: BookReadStatus? = null,
        isRead: Boolean = false,
        addedAt: Long? = null
    ) = BookSummary(
        libraryId = "lib-1",
        id = id,
        fileId = "file-$id",
        title = "Book $index",
        seriesId = "series-1",
        seriesName = "Orbit Saga",
        seriesIndex = index,
        readStatus = status,
        isRead = isRead,
        addedAtMillis = addedAt
    )
}
