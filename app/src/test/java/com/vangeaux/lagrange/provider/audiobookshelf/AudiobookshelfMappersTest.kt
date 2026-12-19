package com.vangeaux.lagrange.provider.audiobookshelf

import com.vangeaux.lagrange.CoverAspectRatio
import com.vangeaux.lagrange.MediaKind
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiobookshelfMappersTest {
    @Test
    fun mapsMinifiedBookDtoAndRejectsNonBookMedia() {
        val row = JSONObject(
            """{"id":"item-7","mediaType":"book","addedAt":1234,"media":{"id":"media-7","metadata":{"title":"The Book","authorName":"A. Author","seriesName":"Saga","genres":["Fantasy"]},"numTracks":2,"numAudioFiles":2,"duration":900,"size":12345}}"""
        )
        val mapped = audiobookshelfBookSummary("lib-1", row, "https://abs.example/proxy/")!!
        assertEquals("lib-1", mapped.libraryId)
        assertEquals("item-7", mapped.id)
        assertEquals("The Book", mapped.title)
        assertEquals("A. Author", mapped.author)
        assertEquals("Saga", mapped.seriesName)
        assertEquals(MediaKind.AUDIO, mapped.mediaKind)
        assertEquals("https://abs.example/proxy/api/items/item-7/cover", mapped.coverUrl)
        assertNull(mapped.streamUrl)

        assertNull(audiobookshelfBookSummary("lib-1", JSONObject("""{"id":"pod","mediaType":"podcast","media":{}}"""), "https://abs.example/"))
    }

    @Test
    fun librarySummaryPreservesAudiobookshelfCoverAspectRatio() {
        val library = AudiobookshelfLibrary(
            id = "library-square",
            name = "Square Covers",
            mediaType = "book",
            coverAspectRatio = CoverAspectRatio.SQUARE
        )

        assertEquals(CoverAspectRatio.SQUARE, library.toLibrarySummary().coverAspectRatio)
    }

    @Test
    fun catalogBookUsesItsAudiobookshelfLibraryCoverAspectRatio() {
        val mapped = audiobookshelfBookSummary(
            libraryId = "library-square",
            row = JSONObject(
                """{"id":"item-square","mediaType":"book","media":{"metadata":{"title":"Square"},"numTracks":1}}"""
            ),
            baseUrl = "https://abs.example/",
            coverAspectRatio = CoverAspectRatio.SQUARE
        )!!

        assertEquals(CoverAspectRatio.SQUARE, mapped.coverAspectRatio)
    }

    @Test
    fun minifiedMixedItemDefaultsToAudioWhenEbookAndAudioAreBothAvailable() {
        val mapped = audiobookshelfBookSummary(
            "lib-1",
            JSONObject(
                """{"id":"mixed","mediaType":"book","media":{"ebookFormat":"epub","numTracks":1,"numAudioFiles":1,"metadata":{"title":"Mixed"}}}"""
            ),
            "https://abs.example/"
        )!!

        assertEquals(MediaKind.AUDIO, mapped.mediaKind)
        assertEquals("https://abs.example/api/items/mixed/cover", mapped.audiobookCoverUrl)
    }

    @Test
    fun mapsServerInProgressBooksByLibraryAndActivityTimeAndExcludesPodcasts() {
        val rows = listOf(
            JSONObject("""{"id":"same","libraryId":"lib-a","mediaType":"book","progressLastUpdate":300,"media":{"metadata":{"title":"First"},"numTracks":1}}"""),
            JSONObject("""{"id":"same","libraryId":"lib-a","mediaType":"book","progressLastUpdate":200,"media":{"metadata":{"title":"Duplicate"},"numTracks":1}}"""),
            JSONObject("""{"id":"same","libraryId":"lib-b","mediaType":"book","progressLastUpdate":100,"media":{"metadata":{"title":"Other library"},"numTracks":1}}"""),
            JSONObject("""{"id":"podcast","libraryId":"lib-a","mediaType":"podcast","progressLastUpdate":400,"media":{"metadata":{"title":"Podcast"}}}""")
        )

        val mapped = audiobookshelfInProgressBookSummaries(
            rows = rows,
            baseUrl = "https://abs.example/",
            coverAspectRatios = mapOf("lib-a" to CoverAspectRatio.SQUARE)
        )

        assertEquals(listOf("lib-a" to "same", "lib-b" to "same"), mapped.map { it.libraryId to it.id })
        assertEquals(listOf(0, 1), mapped.map { it.currentlyReadingTieOrder })
        assertEquals(listOf("First", "Other library"), mapped.map { it.title })
        assertEquals(listOf(300L, 100L), mapped.map { it.lastReadAtMillis })
        assertEquals(listOf(300L, 100L), mapped.map { it.serverLastReadAtMillis })
        assertEquals(CoverAspectRatio.SQUARE, mapped.first().coverAspectRatio)
    }

    @Test
    fun rejectsInvalidCatalogEntriesRatherThanDroppingThem() {
        val error = runCatching {
            audiobookshelfBookSummary("lib-1", JSONObject("""{"mediaType":"book","media":{}}"""), "https://abs.example/")
        }.exceptionOrNull()
        assertTrue(error is AudiobookshelfContractException)
    }

    @Test
    fun detailKeepsProviderFileIdentityForAudioTrackAndEbook() {
        val detail = audiobookshelfDetailInfo(
            "lib-1",
            JSONObject("""{
                "id":"item-7","mediaType":"book",
                "media":{"metadata":{"title":"The Book"},
                    "tracks":[{"ino":"track-ino","metadata":{"filename":"part.m4b","format":"m4b"}}],
                    "ebookFile":{"ino":"ebook-ino","ebookFormat":"epub","metadata":{"filename":"book.epub"}}}
            }"""),
            "https://abs.example/proxy/"
        )
        assertEquals(listOf("track-ino", "ebook-ino"), detail.availableFiles.mapNotNull { it.fileId })
        assertEquals("https://abs.example/proxy/api/items/item-7/file/track-ino", detail.availableFiles[0].book.downloadUrl)
        assertEquals("https://abs.example/proxy/api/items/item-7/ebook/ebook-ino", detail.availableFiles[1].book.downloadUrl)
    }

    @Test
    fun optionalEbookIdentityRemainsAbsentInsteadOfUsingItemId() {
        val baseUrl = "https://abs.example/proxy/"
        val summary = audiobookshelfBookSummary(
            "lib-1",
            JSONObject("""{"id":"item-8","mediaType":"book","media":{"metadata":{"title":"EPUB"},"ebookFile":{"ebookFormat":"epub"}}}"""),
            baseUrl
        )!!
        assertNull(summary.fileId)
        assertEquals("https://abs.example/proxy/api/items/item-8/ebook", summary.downloadUrl)
        assertEquals(
            "https://abs.example/proxy/api/items/item-8/ebook",
            audiobookshelfDownloadEndpoint(baseUrl, summary.id, summary.fileId, MediaKind.EPUB)
        )

        val detail = audiobookshelfDetailInfo(
            "lib-1",
            JSONObject("""{"id":"item-8","mediaType":"book","media":{"metadata":{"title":"EPUB"},"ebookFile":{"ebookFormat":"epub"}}}"""),
            baseUrl
        )
        assertNull(detail.availableFiles.single().fileId)
        assertEquals("https://abs.example/proxy/api/items/item-8/ebook", detail.availableFiles.single().book.downloadUrl)
    }
}
