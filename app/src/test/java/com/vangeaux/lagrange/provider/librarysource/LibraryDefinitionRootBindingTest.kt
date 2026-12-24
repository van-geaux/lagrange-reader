package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.ServerProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryDefinitionRootBindingTest {
    private val localA = LibrarySource("local-a", "Local A", LibrarySourceKind.LOCAL_FOLDER, "content://tree/a")
    private val localB = LibrarySource("local-b", "Local B", LibrarySourceKind.LOCAL_FOLDER, "content://tree/b")
    private val webDav = LibrarySource("dav-a", "WebDAV", LibrarySourceKind.WEBDAV, "https://dav.example/root")
    private val localProfile = ServerProfile("local-profile", LIBRARY_SOURCE_SERVER_URL, PROVIDER_LIBRARY_SOURCE)

    @Test
    fun `legacy migration produces no libraries when there were no registered roots`() {
        assertTrue(migrateLegacyLibraries(emptyList()).isEmpty())
    }

    @Test
    fun `removing a library clears stale local selection but retains its root profile`() {
        val root = LibrarySource("root-a", "Root", LibrarySourceKind.LOCAL_FOLDER, "content://tree/root")
        val profile = localProfile.copy(selectedLibraryId = "removed-library")

        val reconciled = reconcileLibrarySourceProfiles(listOf(profile), listOf(root), emptySet())

        assertEquals(1, reconciled.size)
        assertEquals(profile.id, reconciled.single().id)
        assertEquals(null, reconciled.single().selectedLibraryId)
    }

    @Test
    fun `webdav profile binds only its own registered root without a picker`() {
        val profile = ServerProfile("dav-profile", webDav.root, PROVIDER_WEBDAV, librarySourceId = webDav.id)

        val binding = libraryDefinitionRootBinding(profile, listOf(localA, webDav, localB))

        assertEquals(listOf(webDav), binding.roots)
    }

    @Test
    fun `local uses the most recently registered local root without a picker`() {
        val binding = libraryDefinitionRootBinding(localProfile, listOf(localA, webDav, localB))

        assertEquals(listOf(localB), binding.roots)
    }

    @Test
    fun `single local root auto binds when no library is selected`() {
        val binding = libraryDefinitionRootBinding(localProfile, listOf(localA, webDav))

        assertEquals(listOf(localA), binding.roots)
    }

    @Test
    fun `no registered local root does not bind local library creation`() {
        val binding = libraryDefinitionRootBinding(localProfile, listOf(webDav))

        assertTrue(binding.roots.isEmpty())
    }
}
