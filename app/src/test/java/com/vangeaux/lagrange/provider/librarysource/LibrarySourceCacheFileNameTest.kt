package com.vangeaux.lagrange.provider.librarysource

import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySourceCacheFileNameTest {
    @Test
    fun `cache name never contains source path or display filename`() {
        val filename = librarySourceCacheFileName("source/../../suspicious/name", "../../report.epub")

        assertTrue(filename.matches(Regex("[0-9a-f]{64}\\.bin")))
    }
}
