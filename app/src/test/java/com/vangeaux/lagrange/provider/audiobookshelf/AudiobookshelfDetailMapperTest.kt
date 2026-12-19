package com.vangeaux.lagrange.provider.audiobookshelf

import androidx.media3.common.MimeTypes
import com.vangeaux.lagrange.CoverAspectRatio
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.media3AudioMimeType
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiobookshelfDetailMapperTest {
    @Test
    fun filteredSeriesItemMapsSeriesSequenceObject() {
        val item = JSONObject(
            """{"id":"item-4","mediaType":"book","media":{"metadata":{"title":"Fourth Book","series":{"id":"series-1","name":"Saga","sequence":"4.5"}},"ebookFile":{"ino":"ebook-4","ebookFormat":"epub"}}}"""
        )

        val mapped = audiobookshelfBookSummary("lib", item, "https://abs.example/")

        assertEquals("series-1", mapped?.seriesId)
        assertEquals("Saga", mapped?.seriesName)
        assertEquals(4.5, mapped?.seriesIndex ?: Double.NaN, 0.0)
    }

    @Test
    fun expandedDetailMapsTrackInodesDurationsChaptersAndEbookFileIdentity() {
        val detail = JSONObject(
            """{"id":"item-1","mediaType":"book","media":{"duration":120,"size":7000,"metadata":{"title":"Title","authors":[{"id":"author-1","name":"Author"}],"series":[{"id":"series-1","name":"Saga","sequence":"2"}],"narrators":["Narrator"],"description":"Synopsis","genres":["Fantasy"]},"audioFiles":[{"ino":"track-1","metadata":{"filename":"01.mp3","format":"mp3","size":3000}},{"ino":"track-2","metadata":{"filename":"02.mp3","format":"mp3","size":3000}}],"tracks":[{"ino":"track-1","title":"01.mp3","duration":70,"startOffset":0,"metadata":{"filename":"01.mp3","format":"mp3","size":3000}},{"ino":"track-2","title":"02.mp3","duration":50,"startOffset":70,"metadata":{"filename":"02.mp3","format":"mp3","size":3000}}],"chapters":[{"title":"Start","start":0},{"title":"Next","start":60}],"ebookFile":{"ino":"ebook-9","ebookFormat":"epub","metadata":{"filename":"book.epub","size":1000}}}}"""
        )
        val mapped = audiobookshelfDetailInfo("lib", detail, "https://abs.example/base/")
        assertEquals(MediaKind.AUDIO, mapped.book.mediaKind)
        assertEquals("track-1", mapped.book.fileId)
        assertEquals("mp3", mapped.book.format)
        assertTrue(mapped.book.streamUrl!!.endsWith("/api/items/item-1/file/track-1"))
        assertEquals("series-1", mapped.book.seriesId)
        assertEquals("Saga", mapped.book.seriesName)
        assertEquals(2, mapped.audioChapters.size)
        assertEquals(60_000L, mapped.audioChapters[1].startMs)
        assertEquals(3, mapped.availableFiles.size)
        val tracks = mapped.availableFiles.filter { it.mediaKind == MediaKind.AUDIO }
        assertEquals(listOf("track-1", "track-2"), tracks.map { it.fileId })
        assertEquals(listOf(70_000L, 50_000L), tracks.map { it.durationMs })
        assertEquals(listOf(0L, 70_000L), tracks.map { it.audioCumulativeStartMs })
        assertTrue(tracks.all { it.book.streamUrl!!.contains("/base/api/items/item-1/file/") })
        val ebook = mapped.availableFiles.single { it.mediaKind == MediaKind.EPUB }
        assertEquals("ebook-9", ebook.fileId)
        assertTrue(ebook.book.downloadUrl!!.endsWith("/api/items/item-1/ebook/ebook-9"))
    }

    @Test
    fun mapsPlaybackFormatFromFilenameWhenExtensionIsMissing() {
        val detail = JSONObject(
            """{"id":"item-1","mediaType":"book","media":{"metadata":{"title":"Title"},"tracks":[{"ino":"track-m4b","mimeType":"audio/mp4","duration":120,"metadata":{"filename":"Title.m4b","size":7000}}]}}"""
        )
        val mapped = audiobookshelfDetailInfo("lib", detail, "https://abs.example/")
        val audioFile = mapped.availableFiles.single { it.mediaKind == MediaKind.AUDIO }

        assertEquals("m4b", audioFile.format)
        assertEquals(MimeTypes.AUDIO_MP4, media3AudioMimeType(audioFile.format!!))
    }

    @Test
    fun catalogAudiobookDefaultResolvesTheFirstDetailTrack() {
        val requested = audiobookshelfBookSummary(
            "lib",
            JSONObject(
                """{"id":"item-1","mediaType":"book","media":{"ebookFormat":"epub","numTracks":2,"numAudioFiles":2,"metadata":{"title":"Title"}}}"""
            ),
            "https://abs.example/"
        )!!
        val detail = audiobookshelfDetailInfo(
            "lib",
            JSONObject(
                """{"id":"item-1","mediaType":"book","media":{"metadata":{"title":"Title"},"tracks":[{"ino":"track-1","metadata":{"filename":"01.mp3","format":"mp3"}},{"ino":"track-2","metadata":{"filename":"02.mp3","format":"mp3"}}],"ebookFile":{"ino":"ebook-1","ebookFormat":"epub","metadata":{"filename":"Title.epub"}}}}"""
            ),
            "https://abs.example/"
        )

        val selected = detail.withAudiobookshelfSelectedFile(requested)

        assertEquals(MediaKind.AUDIO, selected.book.mediaKind)
        assertEquals("track-1", selected.book.fileId)
        assertEquals("mp3", selected.book.format)
        assertTrue(selected.book.streamUrl!!.endsWith("/api/items/item-1/file/track-1"))
    }

    @Test
    fun selectedFilePreservesAudiobookshelfLibraryCoverAspectRatio() {
        val detail = audiobookshelfDetailInfo(
            "lib",
            JSONObject(
                """{"id":"item-1","mediaType":"book","media":{"metadata":{"title":"Title"},"tracks":[{"ino":"track-1","metadata":{"filename":"Title.mp3","format":"mp3"}}],"ebookFile":{"ino":"ebook-1","ebookFormat":"epub","metadata":{"filename":"Title.epub"}}}}"""
            ),
            "https://abs.example/"
        )
        val requested = detail.book.copy(
            fileId = "ebook-1",
            format = "epub",
            mediaKind = MediaKind.EPUB,
            coverAspectRatio = CoverAspectRatio.SQUARE
        )

        val selected = detail.withAudiobookshelfSelectedFile(requested)

        assertEquals(CoverAspectRatio.SQUARE, selected.book.coverAspectRatio)
    }

    @Test
    fun mapsPlaybackFormatFromMimeTypeWhenExtensionAndFilenameAreMissing() {
        val detail = JSONObject(
            """{"id":"item-1","mediaType":"book","media":{"metadata":{"title":"Title"},"tracks":[{"ino":"track-m4b","mimeType":"audio/mp4","duration":120,"metadata":{"size":7000}}]}}"""
        )
        val mapped = audiobookshelfDetailInfo("lib", detail, "https://abs.example/")
        val audioFile = mapped.availableFiles.single { it.mediaKind == MediaKind.AUDIO }

        assertEquals("audio/mp4", audioFile.format)
        assertEquals(MimeTypes.AUDIO_MP4, media3AudioMimeType(audioFile.format!!))
    }

    @Test
    fun mapsPlaybackFormatFromAudiobookshelfFileExtension() {
        val detail = JSONObject(
            """{"id":"item-1","mediaType":"book","media":{"metadata":{"title":"Title"},"tracks":[{"ino":"track-m4b","format":"MPEG-4 Part 14","mimeType":"audio/mp4","duration":120,"metadata":{"filename":"Title.m4b","ext":".m4b","size":7000}}]}}"""
        )
        val mapped = audiobookshelfDetailInfo("lib", detail, "https://abs.example/")
        val audioFile = mapped.availableFiles.single { it.mediaKind == MediaKind.AUDIO }
        val selected = mapped.withAudiobookshelfSelectedFile(audioFile.book)

        assertEquals("m4b", audioFile.format)
        assertEquals("m4b", selected.book.format)
        assertEquals(MimeTypes.AUDIO_MP4, media3AudioMimeType(selected.book.format!!))
    }
}
