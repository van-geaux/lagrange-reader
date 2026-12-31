package com.vangeaux.lagrange

import androidx.compose.ui.Alignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

class BookCoverLayoutTest {
    @Test
    fun `cover cache key changes when a downloaded local file becomes available`() {
        val catalogBook = BookSummary(
            libraryId = "opds-root",
            id = "book-1",
            fileId = "acquire-1",
            title = "Book",
            coverUrl = "https://feed.example/covers/book.jpg"
        )
        val localBook = catalogBook.copy(localPath = "/downloads/book.epub")
        val replacedLocalBook = catalogBook.copy(localPath = "/downloads/book-updated.epub")

        assertNotEquals(coverBitmapCacheKey(catalogBook), coverBitmapCacheKey(localBook))
        assertNotEquals(coverBitmapCacheKey(localBook), coverBitmapCacheKey(replacedLocalBook))
    }

    @Test
    fun `cover cache key separates decoded target sizes`() {
        val book = BookSummary(
            libraryId = "library-1",
            id = "book-1",
            fileId = "file-1",
            title = "Book",
            coverUrl = "https://example.test/covers/book.jpg"
        )

        assertNotEquals(
            coverBitmapCacheKey(book, targetWidth = 128, targetHeight = 192),
            coverBitmapCacheKey(book, targetWidth = 256, targetHeight = 384)
        )
    }

    @Test
    fun `small card target selects a smaller decode sample`() {
        assertEquals(
            8,
            calculateCoverSampleSize(
                width = 1600,
                height = 2400,
                targetWidth = 176,
                targetHeight = 264
            )
        )
    }

    @Test
    fun `grid slot follows cover metadata while shelf default remains portrait`() {
        assertEquals(
            CoverAspectRatio.SQUARE.widthToHeight,
            bookCardCoverSlotAspectRatio(CoverAspectRatio.SQUARE, useBookAspectRatio = true)
        )
        assertEquals(
            BOOK_CARD_COVER_SLOT_ASPECT_RATIO,
            bookCardCoverSlotAspectRatio(CoverAspectRatio.SQUARE, useBookAspectRatio = false)
        )
    }

    @Test
    fun `book card cover slot is portrait height with covers bottom aligned`() {
        assertEquals(CoverAspectRatio.PORTRAIT.widthToHeight, BOOK_CARD_COVER_SLOT_ASPECT_RATIO)
        assertSame(Alignment.BottomCenter, BOOK_CARD_COVER_ALIGNMENT)
    }

    @Test
    fun `thumbnail intrinsic ratio keeps the real image through the three to one bounds`() {
        assertEquals(1f / 3f, thumbnailIntrinsicCoverAspectRatio(1000, 3000))
        assertEquals(1f, thumbnailIntrinsicCoverAspectRatio(1000, 1000))
        assertEquals(3f, thumbnailIntrinsicCoverAspectRatio(3000, 1000))
    }

    @Test
    fun `thumbnail intrinsic ratio falls back outside bounds or invalid dimensions`() {
        assertEquals(null, thumbnailIntrinsicCoverAspectRatio(1000, 3001))
        assertEquals(null, thumbnailIntrinsicCoverAspectRatio(3001, 1000))
        assertEquals(null, thumbnailIntrinsicCoverAspectRatio(0, 1000))
        assertEquals(null, thumbnailIntrinsicCoverAspectRatio(1000, 0))
    }
}
