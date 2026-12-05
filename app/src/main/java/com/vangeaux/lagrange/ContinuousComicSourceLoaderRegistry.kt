package com.vangeaux.lagrange

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Shares the deferred series lookup with the reader Activity without blocking its initial launch. */
internal object ContinuousComicSourceLoaderRegistry {
    private class Entry(
        val loader: suspend () -> List<ContinuousComicReaderSource>
    ) {
        val mutex = Mutex()
        var cachedSources: List<ContinuousComicReaderSource>? = null
    }

    private val entries = ConcurrentHashMap<String, Entry>()

    fun register(token: String, loader: suspend () -> List<ContinuousComicReaderSource>) {
        if (token.isNotBlank()) entries[token] = Entry(loader)
    }

    suspend fun load(token: String): List<ContinuousComicReaderSource>? {
        val entry = entries[token] ?: return null
        return entry.mutex.withLock {
            entry.cachedSources ?: entry.loader().also { entry.cachedSources = it }
        }
    }

    fun unregister(token: String) {
        entries.remove(token)
    }
}
