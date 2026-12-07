package com.vangeaux.lagrange

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex

internal data class PaginatedComicVolumeHandoffRequest(
    val token: String,
    val title: String
)

internal class PaginatedComicVolumeHandoffRegistry {
    private data class Pending(
        val direction: ComicVolumeNavigationDirection,
        val request: PaginatedComicVolumeHandoffRequest,
        val state: ReaderState
    )

    private val loaders = ConcurrentHashMap<String, suspend (ComicVolumeNavigationDirection) -> ReaderState?>()
    private val pending = ConcurrentHashMap<String, Pending>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    fun register(
        readerKey: String,
        loader: suspend (ComicVolumeNavigationDirection) -> ReaderState?
    ) {
        pending.remove(readerKey)
        loaders[readerKey] = loader
    }

    fun unregister(readerKey: String) {
        loaders.remove(readerKey)
        pending.remove(readerKey)
    }

    suspend fun prepare(
        readerKey: String,
        direction: ComicVolumeNavigationDirection
    ): PaginatedComicVolumeHandoffRequest? {
        val loader = loaders[readerKey] ?: return null
        val lock = locks.computeIfAbsent(readerKey) { Mutex() }
        lock.lock()
        try {
            pending[readerKey]?.takeIf { it.direction == direction }?.let { return it.request }
            pending.remove(readerKey)
            val state = loader(direction) ?: return null
            if (loaders[readerKey] !== loader) return null
            val request = PaginatedComicVolumeHandoffRequest(
                token = UUID.randomUUID().toString(),
                title = state.book.title
            )
            pending[readerKey] = Pending(direction, request, state)
            return request
        } finally {
            lock.unlock()
        }
    }

    fun consume(readerKey: String, token: String): ReaderState? {
        val value = pending[readerKey] ?: return null
        if (value.request.token != token) return null
        pending.remove(readerKey, value)
        return value.state
    }

    fun dismiss(readerKey: String, token: String) {
        val value = pending[readerKey] ?: return
        if (value.request.token == token) pending.remove(readerKey, value)
    }
}
internal val paginatedComicVolumeHandoffs = PaginatedComicVolumeHandoffRegistry()
