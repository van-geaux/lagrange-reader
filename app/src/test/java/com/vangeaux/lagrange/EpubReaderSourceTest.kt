package com.vangeaux.lagrange

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubReaderSourceTest {
    @Test
    fun remotePublicationIsSelectedWhenNoUsableLocalCopyExists() {
        val url = "https://books.example/api/items/book-1/ebook/file-1"

        assertEquals(
            EpubReaderSource.Remote(url),
            resolveEpubReaderSource(localFile = null, remotePublicationUrl = url)
        )
    }

    @Test
    fun usableLocalCopyTakesPrecedenceOverRemotePublication() {
        val file = Files.createTempFile("epub-source", ".epub").toFile().apply {
            writeBytes(byteArrayOf(1, 2, 3))
        }
        try {
            assertEquals(
                EpubReaderSource.Local(file),
                resolveEpubReaderSource(file, "https://books.example/book.epub")
            )
        } finally {
            file.delete()
        }
    }

    @Test
    fun emptyOrInvalidRemotePublicationIsRejected() {
        val emptyFile = Files.createTempFile("epub-source-empty", ".epub").toFile()
        try {
            assertNull(resolveEpubReaderSource(emptyFile, "file:///private/book.epub"))
            assertNull(resolveEpubReaderSource(null, "https://user:password@books.example/book.epub"))
            assertNull(resolveEpubReaderSource(null, "not a url"))
        } finally {
            emptyFile.delete()
        }
    }

    @Test
    fun remotePublicationFingerprintIsStableAndDoesNotExposeItsUrl() {
        val firstUrl = "https://books.example/api/items/book/ebook/file-1?token=first-secret"
        val secondUrl = "https://books.example/api/items/book/ebook/file-2?token=second-secret"

        val first = remoteEpubPublicationFingerprint(firstUrl)

        assertEquals(first, remoteEpubPublicationFingerprint(firstUrl))
        assertNotEquals(first, remoteEpubPublicationFingerprint(secondUrl))
        assertTrue(first.startsWith("remote-sha256:"))
        assertFalse(first.contains("books.example"))
        assertFalse(first.contains("first-secret"))
    }

    @Test
    fun remoteReaderPositionIdentityPreservesAccountAndSelectedFileScope() {
        val scope = EpubReaderScope(
            serverUrl = "https://books.example",
            profileId = "profile-a",
            providerId = PROVIDER_AUDIOBOOKSHELF,
            accountScope = "account-a"
        )
        val fingerprint = "remote-sha256:source"

        val identity = epubReaderPositionIdentity(
            scope = scope,
            bookId = "book-1",
            fileId = "ebook-1",
            publicationFingerprint = fingerprint
        )

        assertEquals(scope.serverUrl, identity.serverUrl)
        assertEquals(scope.profileId, identity.profileId)
        assertEquals(scope.providerId, identity.providerId)
        assertEquals(scope.accountScope, identity.accountScope)
        assertEquals("book-1", identity.bookId)
        assertEquals("ebook-1", identity.fileId)
        assertEquals(fingerprint, identity.publicationFingerprint)
    }
}
