package com.vangeaux.lagrange

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContinuousComicSourceLoaderRegistryTest {
    @Test
    fun `failed discovery is retried and a later successful result is cached`() = runTest {
        var loaderCalls = 0
        val token = "retry-reader-token"
        ContinuousComicSourceLoaderRegistry.register(token) {
            loaderCalls += 1
            if (loaderCalls == 1) throw IllegalStateException("temporary discovery failure")
            emptyList()
        }

        var firstFailure: Throwable? = null
        try {
            ContinuousComicSourceLoaderRegistry.load(token)
        } catch (error: Throwable) {
            firstFailure = error
        }
        assertEquals(IllegalStateException::class.java, firstFailure?.javaClass)
        assertEquals(emptyList<ContinuousComicReaderSource>(), ContinuousComicSourceLoaderRegistry.load(token))
        assertEquals(emptyList<ContinuousComicReaderSource>(), ContinuousComicSourceLoaderRegistry.load(token))
        assertEquals(2, loaderCalls)

        ContinuousComicSourceLoaderRegistry.unregister(token)
    }

    @Test
    fun `source catalog is cached across reader Activity recreation until launcher finishes`() = runTest {
        var loaderCalls = 0
        val token = "test-reader-token"
        ContinuousComicSourceLoaderRegistry.register(token) {
            loaderCalls += 1
            emptyList()
        }

        assertEquals(emptyList<ContinuousComicReaderSource>(), ContinuousComicSourceLoaderRegistry.load(token))
        assertEquals(emptyList<ContinuousComicReaderSource>(), ContinuousComicSourceLoaderRegistry.load(token))
        assertEquals(1, loaderCalls)

        ContinuousComicSourceLoaderRegistry.unregister(token)
        assertNull(ContinuousComicSourceLoaderRegistry.load(token))
    }
}
