package com.vangeaux.lagrange

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderLifecycleModuleImplTest {
    @Test
    fun `folder source reader skips download access tracking without a storage scope`() = runTest {
        val accessedFileIds = mutableListOf<String>()

        val marked = markDownloadedBookAccessedIfScoped(
            storageScopeId = null,
            fileId = "folder-source:file:book.epub"
        ) { fileId ->
            accessedFileIds += fileId
            true
        }

        assertFalse(marked)
        assertTrue(accessedFileIds.isEmpty())
    }

    @Test
    fun `download access tracking runs when a storage scope exists`() = runTest {
        val accessedFileIds = mutableListOf<String>()

        val marked = markDownloadedBookAccessedIfScoped(
            storageScopeId = "authenticated-account-scope",
            fileId = "download-file"
        ) { fileId ->
            accessedFileIds += fileId
            true
        }

        assertTrue(marked)
        assertEquals(listOf("download-file"), accessedFileIds)
    }

    @Test
    fun `download access tracking skips blank scope or file id`() = runTest {
        val accessedFileIds = mutableListOf<String>()
        val markAccessed: suspend (String) -> Boolean = { fileId ->
            accessedFileIds += fileId
            true
        }

        assertFalse(markDownloadedBookAccessedIfScoped("   ", "download-file", markAccessed))
        assertFalse(markDownloadedBookAccessedIfScoped("account-scope", "   ", markAccessed))
        assertTrue(accessedFileIds.isEmpty())
    }
}
