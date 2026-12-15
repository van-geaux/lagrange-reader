package com.vangeaux.lagrange

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Small process-local LRU for screen payloads. It is intentionally independent from composable
 * lifecycle so revisiting a page can render its last payload before a background refresh starts.
 */
internal class UiContentCache<K : Any, V : Any>(
    private val maxEntries: Int
) {
    private val entries = LinkedHashMap<K, V>(maxEntries, 0.75f, true)

    @Synchronized
    fun get(key: K): V? = entries[key]

    @Synchronized
    fun put(key: K, value: V) {
        entries[key] = value
        while (entries.size > maxEntries) {
            entries.remove(entries.keys.first())
        }
    }
}

/** Tracks real screen loads so best-effort cache warming yields to foreground work. */
internal object UiCacheForegroundLoads {
    private val loads = MutableStateFlow(0)
    val activeCount = loads.asStateFlow()

    suspend fun <T> run(block: suspend () -> T): T {
        loads.update { it + 1 }
        try {
            return block()
        } finally {
            loads.update { current -> (current - 1).coerceAtLeast(0) }
        }
    }
}
