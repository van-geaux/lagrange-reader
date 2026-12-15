package com.vangeaux.lagrange

import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.RippleDefaults
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EinkUiUpdateTest {
    private val book = BookSummary("library", "book-1", "file-1", "Book")
    private val browser = BrowserState(
        serverUrl = "https://books.example.test",
        libraries = emptyList(),
        selectedLibraryId = null,
        books = listOf(book)
    )

    @Test
    fun `shown download percent truncates the way the progress labels do`() {
        for (step in 0..1000) {
            val progress = step / 1000f
            assertEquals("progress $progress", (progress * 100).toInt(), shownDownloadPercent(progress))
        }
        assertEquals(shownDownloadPercent(0.501f), shownDownloadPercent(0.509f))
        assertEquals(99, shownDownloadPercent(0.999f))
        assertNull(shownDownloadPercent(null))
    }

    @Test
    fun `shown download percent is clamped to the bar`() {
        assertEquals(100, shownDownloadPercent(1.7f))
        assertEquals(0, shownDownloadPercent(-0.2f))
    }

    @Test
    fun `format label scrolls as before but never on e-ink or with reduced motion`() {
        assertEquals(Int.MAX_VALUE, formatLabelMarqueeIterations(reduceMotion = false, colorEinkTheme = false))
        assertNull(formatLabelMarqueeIterations(reduceMotion = true, colorEinkTheme = false))
        assertNull(formatLabelMarqueeIterations(reduceMotion = false, colorEinkTheme = true))
    }

    @Test
    fun `a progress tick leaves the screen without progress unchanged`() {
        val downloading = browser.copy(downloadingFileIds = setOf("file-1"))
        val at40 = AppScreen.Browser(downloading.copy(downloadProgressByFileId = mapOf("file-1" to 0.4f)))
        val at41 = AppScreen.Browser(downloading.copy(downloadProgressByFileId = mapOf("file-1" to 0.41f)))

        assertEquals(at40.withoutDownloadProgress(), at41.withoutDownloadProgress())
        assertEquals(mapOf("file-1" to 0.41f), at41.downloadProgress())
        assertNotEquals(at40.withoutDownloadProgress(), AppScreen.Browser(browser).withoutDownloadProgress())
    }

    @Test
    fun `screens without progress pass through unchanged`() {
        val screen = AppScreen.Browser(browser)

        assertSame(screen, screen.withoutDownloadProgress())
        assertSame(AppScreen.Loading, AppScreen.Loading.withoutDownloadProgress())
        assertEquals(emptyMap<String, Float>(), AppScreen.Loading.downloadProgress())
    }

    @Test
    fun `transfer rows take progress from the progress they are given`() {
        val state = browser.copy(
            downloadingFileIds = setOf("file-1"),
            downloadProgressByFileId = mapOf("file-1" to 0.2f)
        )

        assertEquals(0.7f, downloadTransferRows(state, mapOf("file-1" to 0.7f)).single().progress!!, 0f)
        assertEquals(0.2f, downloadTransferRows(state).single().progress!!, 0f)
    }

    @Test
    fun `a card's download state is equal across unrelated browser updates`() {
        val downloading = browser.copy(downloadingFileIds = setOf("file-1"))
        val later = downloading.copy(isRefreshing = true, downloadProgressByFileId = mapOf("file-1" to 0.3f))

        assertEquals(downloading.cardDownloadState(book), later.cardDownloadState(book))
        assertEquals(CardDownloadState(isDownloading = true), downloading.cardDownloadState(book))
    }

    @Test
    fun `a card's download state reports failure and offline`() {
        val state = browser.copy(failedDownloadFileIds = setOf("file-1"), isOfflineSnapshot = true)

        assertEquals(CardDownloadState(failed = true, offline = true), state.cardDownloadState(book))
        assertEquals(CardDownloadState(), (null as BrowserState?).cardDownloadState(book))
        assertEquals(CardDownloadState(), state.cardDownloadState(book.copy(fileId = null)).copy(offline = false))
    }

    @Test
    fun `library card counts a download started from another file of the book`() {
        val other = book.copy(fileId = "file-2", filename = "Part 2.epub")
        val state = browser.copy(
            downloadingFileIds = setOf("file-2"),
            downloadBooksByFileId = mapOf("file-2" to other)
        )

        val cardState = state.libraryCardDownloadState(book)

        assertEquals(true, cardState.isDownloading)
        assertEquals("Part 2.epub", cardState.downloadFilename)
    }

    @Test
    fun `local books shelf is kept per key until it is old`() {
        var now = 1_000L
        val cache = LocalBooksShelfCache(maxAgeMillis = 60_000L, clock = { now })
        val key = LocalBooksShelfKey(account = listOf("server", "profile", 3), revision = 0)
        val books = listOf(book)

        assertNull(cache.cached(key))
        cache.store(key, books)

        assertSame(books, cache.cached(key))
        assertSame(books, cache.fresh(key))
        assertNull(cache.cached(LocalBooksShelfKey(account = listOf("server", "profile", 4), revision = 0)))
        now += 60_000L
        assertNull(cache.fresh(key))
        assertSame(books, cache.cached(key))
    }

    @Test
    fun `a screen opened after local copies changed starts from the account's last shelf`() {
        val cache = LocalBooksShelfCache(maxAgeMillis = 60_000L, clock = { 1_000L })
        val key = LocalBooksShelfKey(account = listOf("server", "profile", 3), revision = 1)
        val books = listOf(book)
        cache.store(key, books)

        val changed = key.copy(revision = 2)

        // Shown until the reload lands, but never taken as the new revision's result.
        assertSame(books, cache.cached(changed))
        assertNull(cache.fresh(changed))
    }

    @Test
    fun `a confirmed empty local books shelf is kept without caching failures`() = runBlocking {
        val cache = LocalBooksShelfCache(maxAgeMillis = 60_000L, clock = { 1_000L })
        val key = LocalBooksShelfKey(account = listOf("server", "profile", 3), revision = 0)

        assertNull(cache.load(key) { null })
        assertNull(cache.fresh(key))
        assertNull(cache.cached(key))

        assertEquals(emptyList<BookSummary>(), cache.load(key) { emptyList() })
        assertEquals(emptyList<BookSummary>(), cache.fresh(key))
        assertEquals(emptyList<BookSummary>(), cache.cached(key))
    }

    @Test
    fun `a return visit starts from the last list, which the library shelf trusts for a minute`() = runBlocking {
        var now = 1_000L
        val cache = LocalBooksShelfCache(maxAgeMillis = 60_000L, clock = { now })
        val key = LocalBooksShelfKey(account = listOf("server", "profile", 3), revision = 1)
        val books = listOf(book)
        var loads = 0
        val loader: suspend () -> List<BookSummary> = {
            loads += 1
            books
        }

        assertNull(cache.cached(key))
        assertSame(books, cache.load(key, loader = loader))
        assertEquals(1, loads)

        // Opened again within a minute: the list shows straight away and isn't read again.
        assertSame(books, cache.cached(key))
        assertSame(books, cache.load(key, loader = loader))
        assertEquals(1, loads)

        // Once it is old, a visit still starts from it but reads local copies again.
        now += 60_000L
        assertSame(books, cache.cached(key))
        assertSame(books, cache.load(key, loader = loader))
        assertEquals(2, loads)
    }

    @Test
    fun `a manual refresh or a delete reads local copies again even when the list is fresh`() = runBlocking {
        val cache = LocalBooksShelfCache(maxAgeMillis = 60_000L, clock = { 1_000L })
        val key = LocalBooksShelfKey(account = listOf("server", "profile", 3), revision = 1)
        val before = listOf(book)
        val refreshed = listOf(book, book.copy(id = "book-2", fileId = "file-2", title = "Second"))
        cache.store(key, before)

        assertSame(refreshed, cache.load(key, reload = true) { refreshed })
        assertSame(refreshed, cache.fresh(key))

        // A delete moves the revision on: the old list shows until the reload lands.
        val deleted = key.copy(revision = 2)
        assertSame(refreshed, cache.cached(deleted))
        assertSame(before, cache.load(deleted) { before })
        assertSame(before, cache.fresh(deleted))
    }

    @Test
    fun `a failed reload keeps the list the screen shows`() = runBlocking {
        val cache = LocalBooksShelfCache(maxAgeMillis = 60_000L, clock = { 1_000L })
        val key = LocalBooksShelfKey(account = listOf("server", "profile", 3), revision = 1)
        val books = listOf(book)
        cache.store(key, books)

        assertNull(cache.load(key, reload = true) { error("card removed") })
        assertSame(books, cache.cached(key))
    }

    @Test
    fun `removing downloads in settings forgets the shelf even when it is cancelled`() = runBlocking {
        val cache = LocalBooksShelfCache(maxAgeMillis = 60_000L, clock = { 1_000L })
        val key = LocalBooksShelfKey(account = listOf("server", "profile", 3), revision = 1)
        cache.store(key, listOf(book))
        assertEquals(3, forgettingLocalBooksShelf(cache) { 3 })
        assertNull(cache.cached(key))

        cache.store(key, listOf(book))
        val removing = CompletableDeferred<Unit>()
        val removal = launch {
            forgettingLocalBooksShelf(cache) {
                assertNull(cache.cached(key))
                // Anything stored while the removal runs is forgotten afterwards too.
                cache.store(key, listOf(book))
                removing.complete(Unit)
                awaitCancellation()
            }
        }
        removing.await()
        // Leaving Settings cancels the removal part way.
        removal.cancelAndJoin()

        assertNull(cache.cached(key))
    }

    @Test
    fun `a list from an older revision leaves out books deleted in the app since`() {
        val cache = LocalBooksShelfCache(maxAgeMillis = 60_000L, clock = { 1_000L })
        val key = LocalBooksShelfKey(account = listOf("server", "profile", 3), revision = 1)
        val second = book.copy(id = "book-2", fileId = "file-2", title = "Second")
        val books = listOf(book, second)
        cache.store(key, books)

        // Deleted from book details or the Downloads screen: the coordinator stamps the new revision.
        val deleted = key.copy(revision = 2)
        assertEquals(listOf(second), cache.cached(deleted, mapOf("file-1" to 2)))
        assertEquals(emptyList<BookSummary>(), cache.cached(deleted, mapOf("file-1" to 2, "file-2" to 2)))
        // A list loaded at the removal's revision already reflects it and is shown as it is.
        assertSame(books, cache.cached(key, mapOf("file-1" to 1)))
    }

    @Test
    fun `a second delete after the worker downloaded the book again hides it`() {
        val cache = LocalBooksShelfCache(maxAgeMillis = 60_000L, clock = { 1_000L })
        // file-1 was deleted at revision 1, the worker downloaded it again, and a visit loaded it.
        val key = LocalBooksShelfKey(account = listOf("server", "profile", 3), revision = 1)
        val books = listOf(book)
        cache.store(key, books)

        // Deleted again: the same file, stamped with the newer revision.
        assertEquals(emptyList<BookSummary>(), cache.cached(key.copy(revision = 2), mapOf("file-1" to 2)))
    }

    @Test
    fun `a removal stamped before the list was loaded doesn't hide a book downloaded again`() {
        val cache = LocalBooksShelfCache(maxAgeMillis = 60_000L, clock = { 1_000L })
        val key = LocalBooksShelfKey(account = listOf("server", "profile", 3), revision = 3)
        val second = book.copy(id = "book-2", fileId = "file-2", title = "Second")
        val books = listOf(book, second)
        cache.store(key, books)

        // file-1 was removed at revision 2, before this list; file-2 at revision 4, after it.
        assertEquals(listOf(book), cache.cached(key.copy(revision = 4), mapOf("file-1" to 2, "file-2" to 4)))
        assertSame(books, cache.cached(key.copy(revision = 4), mapOf("file-1" to 2)))
    }

    @Test
    fun `the downloads screen reads local copies again on entry even when the list is fresh`() = runBlocking {
        val cache = LocalBooksShelfCache(maxAgeMillis = 60_000L, clock = { 1_000L })
        val key = LocalBooksShelfKey(account = listOf("server", "profile", 3), revision = 1)
        val shown = listOf(book)
        cache.store(key, shown)
        var loads = 0
        val loader: suspend () -> List<BookSummary> = {
            loads += 1
            listOf(book.copy())
        }
        val downloads = LocalBooksShelfLoads(cache, reloadOnEntry = true, reloadKey = 0)

        assertSame(shown, cache.cached(key))
        val reloaded = downloads.load(key, reloadKey = 0, loader = loader)
        assertEquals(1, loads)
        // Nothing changed, so the reload equals the list shown and produceState doesn't redraw it.
        assertNotSame(shown, reloaded)
        assertEquals(shown, reloaded)

        // Later loads on the open tab take a fresh list as the shelf does; a refresh reads again.
        downloads.load(key, reloadKey = 0, loader = loader)
        assertEquals(1, loads)
        downloads.load(key, reloadKey = 1, loader = loader)
        assertEquals(2, loads)
    }

    @Test
    fun `the library shelf takes a fresh list on entry`() = runBlocking {
        val cache = LocalBooksShelfCache(maxAgeMillis = 60_000L, clock = { 1_000L })
        val key = LocalBooksShelfKey(account = listOf("server", "profile", 3), revision = 1)
        val shown = listOf(book)
        cache.store(key, shown)
        var loads = 0
        val library = LocalBooksShelfLoads(cache, reloadOnEntry = false, reloadKey = 0)

        assertSame(shown, library.load(key, reloadKey = 0) { loads += 1; emptyList() })
        assertEquals(0, loads)
    }

    @Test
    fun `tap ripples are transparent with reduced motion or the e-ink theme`() {
        val default = RippleConfiguration()

        assertSame(default, tapRippleConfiguration(reduceMotion = false, colorEinkTheme = false, default = default))
        for ((reduceMotion, colorEinkTheme) in listOf(true to false, false to true, true to true)) {
            val quiet = tapRippleConfiguration(reduceMotion, colorEinkTheme, default)!!.rippleAlpha!!
            assertEquals(0f, quiet.pressedAlpha, 0f)
            assertEquals(0f, quiet.draggedAlpha, 0f)
        }
    }

    @Test
    fun `focus and hover stay visible when tap ripples are transparent`() {
        val defaults = RippleDefaults.RippleAlpha
        val themed = RippleConfiguration(color = Color.Red, rippleAlpha = RippleAlpha(0.3f, 0.2f, 0.1f, 0.4f))

        val fromDefaults = tapRippleConfiguration(reduceMotion = true, colorEinkTheme = false, default = RippleConfiguration())!!
        assertEquals(defaults.focusedAlpha, fromDefaults.rippleAlpha!!.focusedAlpha, 0f)
        assertEquals(defaults.hoveredAlpha, fromDefaults.rippleAlpha!!.hoveredAlpha, 0f)
        assertTrue(fromDefaults.rippleAlpha!!.focusedAlpha > 0f)

        val fromTheme = tapRippleConfiguration(reduceMotion = false, colorEinkTheme = true, default = themed)!!
        assertEquals(RippleConfiguration(color = Color.Red, rippleAlpha = RippleAlpha(0f, 0.2f, 0.1f, 0f)), fromTheme)
    }

    @Test
    fun `ripples already turned off stay off`() {
        assertNull(tapRippleConfiguration(reduceMotion = true, colorEinkTheme = true, default = null))
        assertNull(tapRippleConfiguration(reduceMotion = false, colorEinkTheme = false, default = null))
    }

    @Test
    fun `local books shelf key changes with the signed-in session`() {
        val state = browser.copy(profileId = "profile", localBooksRevision = 2)

        assertEquals(localBooksShelfKey(state), localBooksShelfKey(state.copy(isRefreshing = true)))
        assertNotEquals(localBooksShelfKey(state), localBooksShelfKey(state.copy(sessionGeneration = 1)))
        assertNotEquals(localBooksShelfKey(state).account, localBooksShelfKey(state.copy(sessionGeneration = 1)).account)
        assertNotEquals(localBooksShelfKey(state), localBooksShelfKey(state.copy(localBooksRevision = 3)))
        assertEquals(localBooksShelfKey(state).account, localBooksShelfKey(state.copy(localBooksRevision = 3)).account)
        assertNotEquals(localBooksShelfKey(state).account, localBooksShelfKey(state.copy(profileId = "other")).account)
    }

    @Test
    fun `home top row is the first shelf shown, in feed order`() {
        fun top(
            header: Boolean = false,
            reading: Boolean = false,
            onDeck: Boolean = false,
            wantToRead: Boolean = false,
            added: Boolean = false,
            released: Boolean = false,
            updated: Boolean = false,
            read: Boolean = false,
            local: Boolean = false
        ) = homeTopRowKey(header, reading, onDeck, wantToRead, added, released, updated, read, local)

        assertNull(top())
        assertEquals(HOME_ROW_LOCAL_BOOKS, top(local = true))
        assertEquals(HOME_ROW_RECENTLY_ADDED, top(added = true, read = true, local = true))
        assertEquals(HOME_ROW_CURRENTLY_READING, top(reading = true, added = true, local = true))
        assertEquals(HOME_ROW_ON_DECK, top(onDeck = true, wantToRead = true))
        assertEquals(HOME_ROW_WANT_TO_READ, top(wantToRead = true, updated = true))
        assertEquals(HOME_ROW_HEADER, top(header = true, reading = true))
        assertEquals(HOME_ROW_RECENTLY_RELEASED, top(released = true, updated = true))
    }
}
