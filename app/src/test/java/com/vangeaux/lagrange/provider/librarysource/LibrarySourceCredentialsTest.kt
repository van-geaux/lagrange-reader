package com.vangeaux.lagrange.provider.librarysource

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibrarySourceCredentialsTest {
    @Test
    fun `basic credentials use UTF-8 username and password bytes`() {
        assertEquals("Basic dXNlcjpwYXNz", librarySourceBasicAuthorization("user", "pass"))
    }

    @Test
    fun `blank username does not produce an authorization header`() {
        assertNull(librarySourceBasicAuthorization("  ", "pass"))
    }
}
