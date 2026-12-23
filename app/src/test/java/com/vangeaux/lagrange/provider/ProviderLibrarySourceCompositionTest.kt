package com.vangeaux.lagrange.provider

import android.content.ContextWrapper
import com.vangeaux.lagrange.AnnotationsFilter
import com.vangeaux.lagrange.AchievementCatalogueStatus
import com.vangeaux.lagrange.ServerReadingHistoryStatus
import com.vangeaux.lagrange.SessionState
import com.vangeaux.lagrange.UserStatisticsStatus
import kotlinx.coroutines.runBlocking
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_LIBRARY_SOURCE
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_WEBDAV
import com.vangeaux.lagrange.provider.librarysource.FolderOrganization
import com.vangeaux.lagrange.provider.librarysource.LibrarySource
import com.vangeaux.lagrange.provider.librarysource.LibrarySourceKind
import com.vangeaux.lagrange.provider.librarysource.LibrarySourceRepository
import com.vangeaux.lagrange.provider.librarysource.librarySourceRepositoryForProfile
import com.vangeaux.lagrange.provider.librarysource.librarySourceServerProfile
import com.vangeaux.lagrange.provider.librarysource.librarySourceWebDavServerProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderLibrarySourceCompositionTest {
    private val context = ContextWrapper(null)

    @Test
    fun librarySourceProviderResolvesToItsOwnRepository() {
        val repository = resolveProviderRepositoryForProvider(context, PROVIDER_LIBRARY_SOURCE)

        assertTrue(repository is LibrarySourceRepository)
    }

    @Test
    fun librarySourceProfileMatchesOnlyItsSyntheticServerUrl() {
        val profile = librarySourceServerProfile()

        assertTrue(providerProfileMatchesServer(profile, "library-source://local"))
        assertFalse(providerProfileMatchesServer(profile, "library-source://other"))
    }

    @Test
    fun profileRepositoryRoutesOnlyItsLocalFolderOrWebDavSource() {
        val local = LibrarySource(
            "local-one", "Local", LibrarySourceKind.LOCAL_FOLDER,
            "content://local/tree", FolderOrganization.BOOK_AS_FOLDER
        )
        val webDav = LibrarySource(
            "dav-one", "Remote", LibrarySourceKind.WEBDAV,
            "https://dav.example/library/", FolderOrganization.SERIES_AS_FOLDERS
        )
        val secondWebDav = webDav.copy(id = "dav-two", name = "Second remote")
        val sources = listOf(local, webDav, secondWebDav)
        val localRepository = librarySourceRepositoryForProfile(
            context,
            librarySourceServerProfile().copy(selectedLibraryId = local.id),
            sources = { sources }
        )!!
        val webDavRepository = librarySourceRepositoryForProfile(
            context,
            librarySourceWebDavServerProfile(webDav),
            sources = { sources }
        )!!
        val secondWebDavRepository = librarySourceRepositoryForProfile(
            context,
            librarySourceWebDavServerProfile(secondWebDav),
            sources = { sources }
        )!!

        assertEquals(listOf(local), localRepository.configuredSources())
        assertEquals(listOf(webDav), webDavRepository.configuredSources())
        assertEquals(listOf(secondWebDav), secondWebDavRepository.configuredSources())
        assertEquals(PROVIDER_WEBDAV, librarySourceWebDavServerProfile(webDav).providerId)
    }

    @Test
    fun librarySourceUnsupportedFeaturesDoNotUseBookOrbitFallbackModules() = runBlocking {
        val repository = LibrarySourceRepository(context, sources = { emptyList() })

        assertEquals(
            ServerReadingHistoryStatus.UNSUPPORTED,
            resolveProviderReadingSessionModule(repository).loadBookReadingSessions("book").status
        )
        assertFalse(resolveProviderEpubBookmarkModule(repository).isAvailable)
        assertEquals(
            AchievementCatalogueStatus.UNSUPPORTED,
            resolveProviderAchievementModule(repository).loadAchievements().status
        )
        assertEquals(
            UserStatisticsStatus.UNSUPPORTED,
            resolveProviderStatisticsModule(repository).loadUserStatistics().status
        )
        assertEquals(SessionState.Authenticated, resolveProviderLoginModule(repository).getSessionState())
        assertFalse(resolveProviderServerDetectionModule(repository).canReachServer("library-source://local"))
        assertFalse(resolveProviderBackgroundCacheModule(repository).isAvailable)
        assertNull(resolveProviderBookCoverModule(repository).loadCatalogImage("https://example.org/cover.jpg"))
        assertThrowsUnsupported { resolveProviderAnnotationModule(repository).loadAnnotations(AnnotationsFilter()) }
        assertThrowsUnsupported { resolveProviderSmartScopeModule(repository).loadSmartScopes() }
        assertThrowsUnsupported { resolveProviderCollectionCatalogModule(repository).loadCollections() }
        assertThrowsUnsupported { resolveProviderAuthorModule(repository).loadAuthorsCatalog() }
    }

    private fun assertThrowsUnsupported(block: suspend () -> Any?) {
        org.junit.Assert.assertThrows(UnsupportedOperationException::class.java) {
            runBlocking { block() }
        }
    }
}
