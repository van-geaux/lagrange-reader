package com.vangeaux.lagrange.provider.librarysource

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySourceAddMenuValidationTest {
    @Test
    fun `requires HTTPS when both WebDAV credentials are provided`() {
        assertTrue(requiresHttpsForWebDavCredentials("http://dav.example/library", "alice", "password"))
        assertFalse(requiresHttpsForWebDavCredentials("https://dav.example/library", "alice", "password"))
        assertFalse(requiresHttpsForWebDavCredentials("http://dav.example/library", "", ""))
    }

    @Test
    fun `rejects WebDAV root paths containing traversal segments`() {
        assertFalse(isValidWebDavRoot("https://dav.example/library/../private"))
        assertFalse(isValidWebDavRoot("https://dav.example/library/%2e%2e/private"))
    }
}
