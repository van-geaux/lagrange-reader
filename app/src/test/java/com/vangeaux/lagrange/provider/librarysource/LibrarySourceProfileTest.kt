package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.ServerProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySourceProfileTest {
    @Test
    fun `local library profile uses local library display name`() {
        assertEquals("Local libraries", librarySourceServerProfile().displayName)
    }

    @Test
    fun createsStableFolderLibraryProfile() {
        assertEquals(
            ServerProfile(
                id = "library-source-profile",
                serverUrl = "library-source://local",
                providerId = PROVIDER_LIBRARY_SOURCE,
                displayName = "Local libraries",
                localPersistenceScopeId = "local-profile:library-source-profile"
            ),
            librarySourceServerProfile()
        )
    }

    @Test
    fun createsOneStableWebDavProfilePerSourceRoot() {
        val source = LibrarySource(
            id = "source-a",
            name = "Comics",
            kind = LibrarySourceKind.WEBDAV,
            root = "https://dav.example/library/"
        )

        assertEquals(
            ServerProfile(
                id = "webdav-source-source-a",
                serverUrl = "https://dav.example/library/",
                providerId = PROVIDER_WEBDAV,
                displayName = "Comics",
                selectedLibraryId = null,
                localPersistenceScopeId = "local-profile:webdav-source-source-a",
                librarySourceId = "source-a"
            ),
            librarySourceWebDavServerProfile(source)
        )
    }

    @Test
    fun removesStaleWebDavProfilesAndClearsOnlyInvalidFolderSelection() {
        val staleWebDav = librarySourceWebDavServerProfile(
            LibrarySource("stale", "Old", LibrarySourceKind.WEBDAV, "https://dav.example/old")
        )
        val legacyFolderProfile = librarySourceServerProfile().copy(selectedLibraryId = "removed-webdav")
        val validFolder = LibrarySource(
            "local-one", "Local", LibrarySourceKind.LOCAL_FOLDER,
            "content://local/tree"
        )
        val replacementWebDav = LibrarySource(
            "current", "Current", LibrarySourceKind.WEBDAV,
            "https://dav.example/current"
        )

        val result = reconcileLibrarySourceProfiles(
            listOf(staleWebDav, legacyFolderProfile),
            listOf(validFolder, replacementWebDav)
        )

        assertEquals(null, result.first { it.id == legacyFolderProfile.id }.selectedLibraryId)
        assertEquals(listOf("current"), result.filter { it.providerId == PROVIDER_WEBDAV }.map { it.librarySourceId })
        assertEquals(2, result.size)
    }

    @Test
    fun createsDifferentWebDavProfilesForDifferentSourceIdsAtSameRoot() {
        val first = LibrarySource("source-a", "A", LibrarySourceKind.WEBDAV,
            "https://dav.example/library")
        val second = first.copy(id = "source-b", name = "B")

        org.junit.Assert.assertNotEquals(
            librarySourceWebDavServerProfile(first).id,
            librarySourceWebDavServerProfile(second).id
        )
    }

    @Test
    fun `reconciling another root preserves selected child library ids`() {
        val first = LibrarySource("root-a", "A", LibrarySourceKind.WEBDAV, "https://dav.example/a")
        val second = LibrarySource("root-b", "B", LibrarySourceKind.WEBDAV, "https://dav.example/b")
        val profile = librarySourceWebDavServerProfile(first).copy(selectedLibraryId = "library-a")

        val result = reconcileLibrarySourceProfiles(
            listOf(profile),
            listOf(first, second),
            setOf("library-a")
        )

        assertEquals("library-a", result.first { it.librarySourceId == first.id }.selectedLibraryId)
        assertEquals(null, result.first { it.librarySourceId == second.id }.selectedLibraryId)
    }

    @Test
    fun reconcilesExistingWebDavProfilesWithoutChangingTheirIdentityOrOtherProfiles() {
        val source = LibrarySource("source-a", "Renamed", LibrarySourceKind.WEBDAV,
            "https://dav.example/new-root")
        val existing = librarySourceWebDavServerProfile(source).copy(
            serverUrl = "https://dav.example/old-root",
            displayName = "Old name",
            lastUsedAtMillis = 42L
        )
        val unrelated = ServerProfile("bookorbit-profile", "https://books.example", displayName = "Books")

        val result = reconcileLibrarySourceProfiles(listOf(existing, unrelated), listOf(source))

        assertEquals(2, result.size)
        assertEquals(existing.id, result.first { it.providerId == PROVIDER_WEBDAV }.id)
        assertEquals(42L, result.first { it.providerId == PROVIDER_WEBDAV }.lastUsedAtMillis)
        assertEquals("https://dav.example/new-root", result.first { it.providerId == PROVIDER_WEBDAV }.serverUrl)
        assertEquals("Renamed", result.first { it.providerId == PROVIDER_WEBDAV }.displayName)
        assertEquals(unrelated, result.first { it.id == unrelated.id })
    }
}
