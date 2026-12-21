package com.vangeaux.lagrange.provider.librarysource

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibrarySourceAuthorizationTest {
    @Test
    fun encodesBasicAuthorizationWithUtf8() {
        assertEquals("Basic YWxpY2U6cMOkc3M=", librarySourceBasicAuthorization("alice", "päss"))
    }

    @Test
    fun omitsAuthorizationWhenUsernameOrPasswordIsBlank() {
        assertNull(librarySourceBasicAuthorization("", "secret"))
        assertNull(librarySourceBasicAuthorization("alice", ""))
    }
}
