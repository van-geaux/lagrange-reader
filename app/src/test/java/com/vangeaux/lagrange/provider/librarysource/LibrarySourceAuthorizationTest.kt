package com.vangeaux.lagrange.provider.librarysource

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibrarySourceAuthorizationTest {
    @Test
    fun `library view requests credentials by registered root identity`() {
        val root = LibrarySource(
            id = "root-a",
            name = "Dav",
            kind = LibrarySourceKind.WEBDAV,
            root = "https://dav.example/library"
        )
        val library = LibraryDefinition(
            id = "library-a",
            rootId = root.id,
            name = "Series A",
            relativePath = "Series A",
            organization = LibraryOrganization.FILE_AS_BOOK
        )
        val view = librarySourceView(root, library)
        val requested = mutableListOf<String>()

        val headers = librarySourceAuthorizationHeaders(listOf(view), "https://dav.example/library/Series%20A/book.epub") { id ->
            requested += id
            "Basic root-secret"
        }

        assertEquals(listOf("root-a"), requested)
        assertEquals(mapOf("Authorization" to "Basic root-secret"), headers)
    }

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
