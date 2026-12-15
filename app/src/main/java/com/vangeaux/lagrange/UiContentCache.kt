package com.vangeaux.lagrange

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
