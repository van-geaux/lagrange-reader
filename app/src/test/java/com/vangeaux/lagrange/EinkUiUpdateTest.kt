package com.vangeaux.lagrange

import androidx.compose.material3.RippleConfiguration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
    fun `download progress is rounded to the whole percents the UI shows`() {
        assertEquals(0.5f, normalizedDownloadProgress(0.504f)!!, 0f)
        assertEquals(0.5f, normalizedDownloadProgress(0.4951f)!!, 0f)
        assertEquals(0.4f, normalizedDownloadProgress(0.4f)!!, 0f)
        assertEquals(normalizedDownloadProgress(0.501f), normalizedDownloadProgress(0.503f))
        assertNull(normalizedDownloadProgress(null))
    }

    @Test
    fun `download progress is clamped to the bar`() {
        assertEquals(1f, normalizedDownloadProgress(1.7f)!!, 0f)
        assertEquals(0f, normalizedDownloadProgress(-0.2f)!!, 0f)
    }

    @Test
    fun `format label scrolls a few times and never on e-ink or with reduced motion`() {
        assertEquals(FORMAT_LABEL_MARQUEE_ITERATIONS, formatLabelMarqueeIterations(reduceMotion = false, colorEinkTheme = false))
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
        val key = listOf("server", "profile", 3)
        val books = listOf(book)

        assertNull(cache.cached(key))
        cache.store(key, books)

        assertSame(books, cache.cached(key))
        assertSame(books, cache.fresh(key))
        assertNull(cache.cached(listOf("server", "profile", 4)))
        now += 60_000L
        assertNull(cache.fresh(key))
        assertSame(books, cache.cached(key))
    }

    @Test
    fun `tap ripples are off with reduced motion or the e-ink theme`() {
        val default = RippleConfiguration()

        assertSame(default, tapRippleConfiguration(reduceMotion = false, colorEinkTheme = false, default = default))
        assertNull(tapRippleConfiguration(reduceMotion = true, colorEinkTheme = false, default = default))
        assertNull(tapRippleConfiguration(reduceMotion = false, colorEinkTheme = true, default = default))
    }
}
