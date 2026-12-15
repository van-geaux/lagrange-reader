package com.vangeaux.lagrange

import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UiCacheWarmupTest {
    private val browserState = BrowserState(
        serverUrl = "https://books.example.test",
        libraries = emptyList(),
        selectedLibraryId = null,
        books = emptyList()
    )

    @Test
    fun `warmup runs for any stable browser destination and yields to foreground work`() {
        assertTrue(shouldRunUiCacheWarmup(browserState, foregroundLoads = 0))
        assertFalse(shouldRunUiCacheWarmup(browserState, foregroundLoads = 1))
        assertFalse(shouldRunUiCacheWarmup(browserState.copy(isLoadingBooks = true), 0))
        assertFalse(shouldRunUiCacheWarmup(browserState.copy(isCatalogSyncing = true), 0))
        assertFalse(shouldRunUiCacheWarmup(browserState.copy(isRefreshing = true), 0))
        assertFalse(shouldRunUiCacheWarmup(browserState.copy(isOfflineSnapshot = true), 0))
        assertFalse(shouldRunUiCacheWarmup(browserState.copy(downloadingFileIds = setOf("file-1")), 0))
    }

    @Test
    fun `foreground load tracking is released after success failure and cancellation`() = runTest {
        UiCacheForegroundLoads.run { delay(10) }
        assertEquals(0, UiCacheForegroundLoads.activeCount.value)

        runCatching { UiCacheForegroundLoads.run { error("failed") } }
        assertEquals(0, UiCacheForegroundLoads.activeCount.value)

        val foreground = launch {
            UiCacheForegroundLoads.run { awaitCancellation() }
        }
        yield()
        assertEquals(1, UiCacheForegroundLoads.activeCount.value)
        foreground.cancelAndJoin()
        assertEquals(0, UiCacheForegroundLoads.activeCount.value)
    }

    @Test
    fun `warmup uses bounded concurrency without fixed gaps`() = runTest {
        var active = 0
        var maxActive = 0
        var completed = 0
        val tasks = List<suspend () -> Unit>(6) {
            {
                active += 1
                maxActive = maxOf(maxActive, active)
                delay(100)
                active -= 1
                completed += 1
            }
        }

        runUiCacheWarmup(tasks, concurrency = 2)

        assertEquals(6, completed)
        assertEquals(2, maxActive)
        assertEquals(300L, testScheduler.currentTime)
    }

    @Test
    fun `one failed warmup task does not block the remaining tasks`() = runTest {
        var completed = 0
        val tasks = listOf<suspend () -> Unit>(
            { error("failed endpoint") },
            { completed += 1 }
        )

        runUiCacheWarmup(tasks, concurrency = 2)

        assertEquals(1, completed)
    }

    @Test
    fun `warmup writes completed payloads into the shared UI cache`() = runTest {
        val cache = UiContentCache<String, List<Int>>(4)
        runUiCacheWarmup(
            listOf(
                { cache.put("series", listOf(1, 2)) },
                { cache.put("empty", emptyList()) }
            )
        )

        assertEquals(listOf(1, 2), cache.get("series"))
        assertEquals(emptyList<Int>(), cache.get("empty"))
    }

    @Test
    fun `a hanging warmup task times out and releases its slot`() = runTest {
        var completed = 0
        val tasks = listOf<suspend () -> Unit>(
            { delay(60_000) },
            { delay(100); completed += 1 }
        )

        runUiCacheWarmup(tasks, concurrency = 1)

        assertEquals(1, completed)
        assertEquals(5_100L, testScheduler.currentTime)
    }
}
