package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.ServerProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySourceProfileTest {
    @Test
    fun createsStableFolderLibraryProfile() {
        assertEquals(
            ServerProfile(
                id = "library-source-profile",
                serverUrl = "library-source://local",
                providerId = PROVIDER_LIBRARY_SOURCE,
                displayName = "Folder libraries",
                localPersistenceScopeId = "local-profile:library-source-profile"
            ),
            librarySourceServerProfile()
        )
    }
}
