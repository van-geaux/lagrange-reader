package com.vangeaux.lagrange

import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UiCacheWarmupTest {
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
}
