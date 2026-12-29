package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_LIBRARY_SOURCE
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_WEBDAV
import java.io.File
import kotlin.io.path.createTempDirectory

class ServerProfileTest {
    @Test
    fun localLibraryProviderBadgeUsesLocalLabelWithoutChangingProviderIdentity() {
        assertEquals("local", serverProviderBadgeLabel(PROVIDER_LIBRARY_SOURCE))
        assertEquals("webdav", serverProviderBadgeLabel(PROVIDER_WEBDAV))
        assertEquals("library-source", PROVIDER_LIBRARY_SOURCE)
    }

    @Test
    fun onlyLocalAndWebDavProfilesCanBeRemovedFromLibraryBrowser() {
        val local = ServerProfile("local", "library-source://local", PROVIDER_LIBRARY_SOURCE)
        val webDav = ServerProfile("webdav", "https://dav.example/books", PROVIDER_WEBDAV)
        val bookOrbit = ServerProfile("bookorbit", "https://books.example", PROVIDER_BOOKORBIT)

        assertTrue(canRemoveConfiguredLibraryProfile(local, isCurrent = false))
        assertTrue(canRemoveConfiguredLibraryProfile(webDav, isCurrent = false))
        assertFalse(canRemoveConfiguredLibraryProfile(bookOrbit, isCurrent = false))
        assertFalse(canRemoveConfiguredLibraryProfile(local, isCurrent = true))
    }

    @Test
    fun onlyLocalAndWebDavProvidersCanRemoveLibraryDefinitions() {
        assertTrue(canRemoveLibraryDefinition(ServerProfile("local", "library-source://local", PROVIDER_LIBRARY_SOURCE)))
        assertTrue(canRemoveLibraryDefinition(ServerProfile("webdav", "https://dav.example/books", PROVIDER_WEBDAV)))
        assertFalse(canRemoveLibraryDefinition(ServerProfile("bookorbit", "https://books.example", PROVIDER_BOOKORBIT)))
        assertFalse(canRemoveLibraryDefinition(null))
    }

    @Test
    fun profileIdentityNormalizesEquivalentServerUrls() {
        assertEquals(
            serverProfileId("https://books.example/"),
            serverProfileId(" HTTPS://BOOKS.EXAMPLE ")
        )
    }

    @Test
    fun profileIdentitySeparatesDifferentServers() {
        assertNotEquals(
            serverProfileId("https://one.example"),
            serverProfileId("https://two.example")
        )
    }

    @Test
    fun generatedProfileIdsSeparateAccountsOnTheSameServer() {
        assertNotEquals(newServerProfileId(), newServerProfileId())
    }

    @Test
    fun downloadStoresSeparateSameUrlProfiles() = kotlinx.coroutines.test.runTest {
        val filesDir = createTempDirectory(prefix = "profile-scope").toFile()
        try {
            val first = DownloadStore(filesDir, "profile-one")
            val second = DownloadStore(filesDir, "profile-two")
            val record = DownloadRecord(
                serverUrl = "https://books.example",
                fileId = "file-1",
                bookId = "book-1",
                title = "Book",
                localPath = File(filesDir, "missing.epub").absolutePath,
                mediaKind = MediaKind.EPUB,
                status = DownloadRecordStatus.INTERRUPTED
            )

            first.save(record)

            assertEquals(1, first.readAll("https://books.example").size)
            assertEquals(0, second.readAll("https://books.example").size)
        } finally {
            filesDir.deleteRecursively()
        }
    }

    @Test
    fun KavitaProviderHasAnExplicitProfileIdentity() {
        assertEquals("kavita", PROVIDER_KAVITA)
        assertEquals(
            PROVIDER_KAVITA,
            ServerProfile(
                id = "https://demo.kavitareader.com",
                serverUrl = "https://demo.kavitareader.com",
                providerId = PROVIDER_KAVITA
            ).providerId
        )
    }

    @Test
    fun AudiobookshelfProviderHasAnExplicitProfileIdentityAndDisplayName() {
        assertEquals("audiobookshelf", PROVIDER_AUDIOBOOKSHELF)
        assertEquals("Audiobookshelf", serverProviderDisplayName(PROVIDER_AUDIOBOOKSHELF))
        assertEquals(PROVIDER_AUDIOBOOKSHELF, ServerProfile(
            id = "profile-audiobookshelf",
            serverUrl = "https://books.example",
            providerId = PROVIDER_AUDIOBOOKSHELF
        ).providerId)
    }

    @Test
    fun GrimmoryProviderHasAnExplicitProfileIdentityAndDisplayName() {
        assertEquals("grimmory", PROVIDER_GRIMMORY)
        assertEquals("Grimmory", serverProviderDisplayName(PROVIDER_GRIMMORY))
        assertEquals(
            PROVIDER_GRIMMORY,
            ServerProfile(
                id = "profile-grimmory",
                serverUrl = "https://books.example",
                providerId = PROVIDER_GRIMMORY
            ).providerId
        )
    }
}
