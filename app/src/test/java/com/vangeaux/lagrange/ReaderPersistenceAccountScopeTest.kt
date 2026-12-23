package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderPersistenceAccountScopeTest {
    @Test
    fun `local profile gets stable persistence scope without claiming remote authentication`() {
        val localProfile = ServerProfile(
            id = "library-source-profile",
            serverUrl = "library-source://local",
            providerId = "library-source",
            localPersistenceScopeId = localProfilePersistenceScopeId("library-source-profile")
        )

        assertEquals("local-profile:library-source-profile", readerPersistenceAccountScope(localProfile, null))
        assertEquals("authoritative-account", readerPersistenceAccountScope(localProfile, "authoritative-account"))
        assertNull(readerPersistenceAccountScope(ServerProfile("remote", "https://example.test"), null))
        assertEquals(
            true,
            persistenceServerUrlsMatch("library-source://local", "library-source://local/")
        )
        assertEquals(
            false,
            persistenceServerUrlsMatch("library-source://local", "library-source://other")
        )
        assertEquals(
            false,
            persistenceServerUrlsMatch("library-source://local?token=x", "library-source://local?token=x")
        )
    }
}
