package com.vangeaux.lagrange

import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.session.CommandButton
import java.nio.file.Files
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.readium.r2.shared.util.mediatype.MediaType

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ReadiumAudioPlaybackTest {

    @Test
    fun readerLeaseWakeRunsOnlyAfterPlayerResourcesCloseEvenOnFailure() {
        val events = mutableListOf<String>()

        val failure = runCatching {
            closeReaderResourceBeforeLeaseWake(
                closeResource = {
                    events += "player-closed"
                    throw IllegalStateException("close failed")
                },
                releaseLease = { events += "lease-released" }
            )
        }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertEquals(listOf("player-closed", "lease-released"), events)
    }

    @Test
    fun audiobookPreparationProtectsEveryLocalPlaylistFileBeforeOpen() {
        val files = listOf(
            file("part-1", null).copy(book = file("part-1", null).book.copy(localPath = "/books/1.mp3")),
            file("part-2", null).copy(book = file("part-2", null).book.copy(localPath = "/books/2.mp3"))
        )
        val book = files.first().book.copy(fileId = "group")

        val leases = audioReaderLeaseSpecs("preparing", book, files)

        assertEquals(listOf("part-1", "part-2"), leases.map { it.fileId })
        assertEquals(listOf("/books/1.mp3", "/books/2.mp3"), leases.map { it.localPath })
        assertEquals(listOf("preparing:0", "preparing:1"), leases.map { it.ownerId })
    }

    @Test
    fun audiobookPreviewBannerVisibilityFollowsCurrentEmittedSessionMode() {
        assertEquals(false, shouldShowAudiobookPreviewBanner(ReaderLaunchMode.NORMAL))
        assertEquals(true, shouldShowAudiobookPreviewBanner(ReaderLaunchMode.PREVIEW))
        assertEquals(false, shouldShowAudiobookPreviewBanner(ReaderLaunchMode.NORMAL))
    }

    @Test
    fun audiobookAudioAttributesUseSpeechMediaPolicy() {
        val attributes = audiobookMedia3AudioAttributes()

        assertEquals(C.USAGE_MEDIA, attributes.usage)
        assertEquals(C.AUDIO_CONTENT_TYPE_SPEECH, attributes.contentType)
    }

    @Test
    fun audiobookAudioFocusPolicyUsesTheCurrentPreference() {
        var pauseForAudioInterruptions: Boolean? = null

        configureAudiobookAudioFocus(
            setAudioAttributes = { _, shouldPause ->
                pauseForAudioInterruptions = shouldPause
            },
            pauseForAudioInterruptions = false
        )

        assertEquals(false, pauseForAudioInterruptions)

        configureAudiobookAudioFocus(
            setAudioAttributes = { _, shouldPause ->
                pauseForAudioInterruptions = shouldPause
            },
            pauseForAudioInterruptions = true
        )

        assertEquals(true, pauseForAudioInterruptions)
    }

    private fun file(
        id: String,
        streamUrl: String?,
        format: String = "mp3",
        filename: String? = "$id.mp3",
        durationMs: Long? = 100_000L,
        mediaKind: MediaKind = MediaKind.AUDIO
    ): BookFileOption {
        val book = BookSummary(
            libraryId = "lib",
            id = "book-1",
            fileId = id,
            title = "Book Title",
            author = "Book Author",
            format = format,
            mediaKind = mediaKind,
            streamUrl = streamUrl
        )
        return BookFileOption(book = book, filename = filename, durationMs = durationMs)
    }

    @Test
    fun buildAudiobookMediaItemSpecsPreservesServerOrderWithStableIdsAndMetadata() {
        val files = listOf(
            file("f1", "https://server/stream/f1"),
            file("f2", "https://server/stream/f2")
        )

        val specs = buildAudiobookMediaItemSpecs(files)

        assertEquals(2, specs.size)
        assertEquals("f1", specs[0].fileId)
        assertEquals("https://server/stream/f1", specs[0].streamUrl)
        assertEquals(MimeTypes.AUDIO_MPEG, specs[0].mimeType)
        assertEquals("f1.mp3", specs[0].title)
        assertEquals("Book Author", specs[0].artist)
        assertEquals("f2", specs[1].fileId)
        assertEquals("https://server/stream/f2", specs[1].streamUrl)
    }

    @Test
    fun audioProgressPositionKeepsLogicalFileIdSeparateFromActiveTrackCoordinates() {
        val tracks = listOf(
            file("shared-file", "https://server/stream?trackIndex=0", filename = "Track 1.mp3")
                .copy(playbackItemId = "grimmory:42:track-0", audioTrackIndex = 0, audioCumulativeStartMs = 0L),
            file("shared-file", "https://server/stream?trackIndex=1", filename = "Track 2.mp3")
                .copy(playbackItemId = "grimmory:42:track-1", audioTrackIndex = 1, audioCumulativeStartMs = 10_000L)
        )

        val progress = resolveAudioProgressPosition(tracks, "grimmory:42:track-1", 2_500L)

        assertEquals(AudioProgressPosition(12_500L, 1, 2_500L), progress)
    }

    @Test
    fun restoredAudioCoordinatesBecomeThePlayerPlaylistIndexAndTrackLocalOffset() {
        val tracks = listOf(
            file("shared-file", "https://server/stream?trackIndex=0").copy(
                playbackItemId = "grimmory:42:track-0", audioTrackIndex = 0, audioCumulativeStartMs = 0L
            ),
            file("shared-file", "https://server/stream?trackIndex=1").copy(
                playbackItemId = "grimmory:42:track-1", audioTrackIndex = 1, audioCumulativeStartMs = 10_000L
            )
        )
        val book = tracks.first().book.copy(
            audioProgressPosition = AudioProgressPosition(12_500L, 1, 2_500L)
        )

        val position = resolveInitialAudiobookPosition(tracks, book, initialPositionMs = 12_500L)

        assertEquals(1, position?.fileIndex)
        assertEquals("grimmory:42:track-1", position?.playbackItemId)
        assertEquals(2_500L, position?.positionMs)
    }

    @Test
    fun folderAudiobookPlaylistKeepsProviderFileIdSeparateFromTrackMediaIds() {
        val files = listOf(
            file("shared-file", "https://server/stream?trackIndex=0", filename = "Track 1.mp3")
                .copy(playbackItemId = "grimmory:42:track-0", audioTrackIndex = 0),
            file("shared-file", "https://server/stream?trackIndex=1", filename = "Track 2.mp3")
                .copy(playbackItemId = "grimmory:42:track-1", audioTrackIndex = 1)
        )

        val playlist = prepareAudiobookPlaylist(files)

        assertEquals(listOf("shared-file", "shared-file"), playlist.files.map { it.fileId })
        assertEquals(listOf("grimmory:42:track-0", "grimmory:42:track-1"), playlist.specs.map { it.fileId })
    }

    @Test
    fun buildAudiobookMediaItemSpecsSkipsEntriesMissingStreamUrlFileIdOrMimeType() {
        val files = listOf(
            file("f1", "https://server/stream/f1"),
            file("f2", null),
            file(id = "f3", streamUrl = "https://server/stream/f3", format = "epub")
        )

        val specs = buildAudiobookMediaItemSpecs(files)

        assertEquals(1, specs.size)
        assertEquals("f1", specs[0].fileId)
    }

    @Test
    fun preparedPlaylistUsesTheExactSameFilesForMediaItemsAndTimelineSeeking() {
        val files = listOf(
            file("f1", "https://server/stream/f1", durationMs = 100_000L),
            file("missing-source", null, durationMs = 50_000L),
            file("f2", "https://server/stream/f2", durationMs = 200_000L)
        )

        val playlist = prepareAudiobookPlaylist(files)
        val target = resolveSeekTarget(playlist.files, 100_500L)

        assertEquals(listOf("f1", "f2"), playlist.specs.map { it.fileId })
        assertEquals(listOf("f1", "f2"), playlist.files.map { it.fileId })
        assertEquals(1, target?.fileIndex)
        assertEquals("f2", target?.fileId)
        assertEquals(500L, target?.positionMs)
    }

    @Test
    fun sameBookSessionReuseRequiresTheSameOrderedPhysicalFileManifest() {
        val existing = listOf(
            file("f1", "https://server/stream/f1", durationMs = 100_000L)
        )
        val corrected = listOf(
            file("f1", "https://server/stream/f1", durationMs = 100_000L),
            file("f2", "https://server/stream/f2", durationMs = 200_000L)
        )

        assertEquals(false, hasSameAudiobookPlaybackManifest(existing, corrected))
        assertEquals(true, hasSameAudiobookPlaybackManifest(corrected, corrected))
        assertEquals(false, hasSameAudiobookPlaybackManifest(corrected, corrected.reversed()))
    }

    @Test
    fun restorationSelectsTheSavedLaterPhysicalFileByStableId() {
        val mediaItemIds = listOf("f1", "f2", "f3")

        assertEquals(2, resolveInitialAudiobookMediaItemIndex(mediaItemIds, "f3"))
        assertEquals(0, resolveInitialAudiobookMediaItemIndex(mediaItemIds, "unknown"))
    }

    @Test
    fun serverAggregateDurationIsAuthoritativeForMultipartSeekbar() {
        val files = listOf(
            file("f1", "https://server/stream/f1", durationMs = null),
            file("f2", "https://server/stream/f2", durationMs = null)
        )

        assertEquals(600_000L, resolveTotalDurationMs(files, 100_000L, 600_000L))
    }

    @Test
    fun partiallyDownloadedMultipartAudiobookStillUsesThePlaylistEngine() {
        assertEquals(false, shouldUseSingleFileAudioEngine(true, 3))
        assertEquals(true, shouldUseSingleFileAudioEngine(true, 1))
        assertEquals(false, shouldUseSingleFileAudioEngine(false, 3))
    }

    @Test
    fun preparedLocalPlaylistUsesMedia3EvenWhenOnlyOneMultipartTrackIsAvailable() {
        assertEquals(true, shouldUsePlaylistMedia3Audio(1))
        assertEquals(true, shouldUsePlaylistMedia3Audio(2))
        assertEquals(false, shouldUsePlaylistMedia3Audio(0))
    }

    @Test
    fun resolveAbsolutePositionMsMapsFileRelativePositionAcrossTracks() {
        val files = listOf(
            file("f1", "https://server/stream/f1", durationMs = 100_000L),
            file("f2", "https://server/stream/f2", durationMs = 200_000L)
        )

        assertEquals(100_500L, resolveAbsolutePositionMs(files, "f2", 500L))
        assertEquals(500L, resolveAbsolutePositionMs(files, "f1", 500L))
        assertEquals(500L, resolveAbsolutePositionMs(files, null, 500L))
    }

    @Test
    fun resolveTotalDurationMsPrefersKnownFileDurationsOverPlayerFallback() {
        val files = listOf(
            file("f1", "https://server/stream/f1", durationMs = 100_000L),
            file("f2", "https://server/stream/f2", durationMs = 200_000L)
        )

        assertEquals(300_000L, resolveTotalDurationMs(files, fallbackDurationMs = 999L))
        assertEquals(999L, resolveTotalDurationMs(emptyList(), fallbackDurationMs = 999L))
    }

    @Test
    fun resolveSeekTargetMapsAbsolutePositionToTrackAndOffset() {
        val files = listOf(
            file("f1", "https://server/stream/f1", durationMs = 100_000L),
            file("f2", "https://server/stream/f2", durationMs = 200_000L)
        )

        val target = resolveSeekTarget(files, 100_500L)

        assertEquals(1, target?.fileIndex)
        assertEquals("f2", target?.fileId)
        assertEquals(500L, target?.positionMs)
    }

    @Test
    fun playerSeekTargetResolvesTheFinalMedia3IndexByStableFileId() {
        val files = listOf(
            file("f1", "https://server/stream/f1", durationMs = 100_000L),
            file("f2", "https://server/stream/f2", durationMs = 200_000L)
        )

        val target = resolvePlayerSeekTarget(files, listOf("f2", "f1"), 100_500L)

        assertEquals(0, target?.fileIndex)
        assertEquals("f2", target?.fileId)
        assertEquals(500L, target?.positionMs)
    }

    @Test
    fun playerSeekTargetsUseOneThreeFileBookTimelineAcrossBothBoundaries() {
        val files = listOf(
            file("f1", "https://server/stream/f1", durationMs = 100_000L),
            file("f2", "https://server/stream/f2", durationMs = 200_000L),
            file("f3", "https://server/stream/f3", durationMs = 300_000L)
        )
        val mediaItemIds = listOf("f1", "f2", "f3")

        val endOfFirst = resolvePlayerSeekTarget(files, mediaItemIds, 99_999L)
        val startOfSecond = resolvePlayerSeekTarget(files, mediaItemIds, 100_000L)
        val chapterInSecond = resolvePlayerSeekTarget(files, mediaItemIds, 150_000L)
        val startOfThird = resolvePlayerSeekTarget(files, mediaItemIds, 300_000L)
        val chapterInThird = resolvePlayerSeekTarget(files, mediaItemIds, 450_000L)

        assertEquals(0, endOfFirst?.fileIndex)
        assertEquals(99_999L, endOfFirst?.positionMs)
        assertEquals(1, startOfSecond?.fileIndex)
        assertEquals(0L, startOfSecond?.positionMs)
        assertEquals(1, chapterInSecond?.fileIndex)
        assertEquals(50_000L, chapterInSecond?.positionMs)
        assertEquals(2, startOfThird?.fileIndex)
        assertEquals(0L, startOfThird?.positionMs)
        assertEquals(2, chapterInThird?.fileIndex)
        assertEquals(150_000L, chapterInThird?.positionMs)
    }

    @Test
    fun resolveSeekTargetUsesTheSameTrackSetAsTheMedia3Playlist() {
        val files = listOf(
            file("f1", "https://server/stream/f1", durationMs = 100_000L),
            file("supplement", "https://server/stream/supplement", durationMs = 50_000L)
                .copy(role = "supplement"),
            file("f2", "https://server/stream/f2", durationMs = 200_000L)
        )

        val target = resolveSeekTarget(files, 100_500L)

        assertEquals(1, target?.fileIndex)
        assertEquals("f2", target?.fileId)
        assertEquals(500L, target?.positionMs)
    }

    @Test
    fun resolveSeekTargetReturnsNullForSingleTrackAudiobooks() {
        val files = listOf(file("f1", "https://server/stream/f1", durationMs = 100_000L))

        assertNull(resolveSeekTarget(files, 50L))
    }

    @Test
    fun activeBookSummaryForActiveFileSwitchesFileIdAndStreamAndFallsBackToBookMetadata() {
        val bookLevel = BookSummary(
            libraryId = "lib",
            id = "book-1",
            fileId = "f1",
            title = "Gone Girl",
            author = "Gillian Flynn",
            format = "mp3",
            mediaKind = MediaKind.AUDIO,
            streamUrl = "https://server/stream/f1",
            coverUrl = "https://server/cover.jpg",
            audioChapters = listOf(AudiobookChapter(title = "Part One", startMs = 0L))
        )
        val files = listOf(
            file("f1", "https://server/stream/f1"),
            file("f2", "https://server/stream/f2")
        )

        val active = activeBookSummaryForActiveFile(bookLevel, files, "f2")

        assertEquals("f2", active.fileId)
        assertEquals("https://server/stream/f2", active.streamUrl)
        assertEquals("Gone Girl", active.title)
        assertEquals("Gillian Flynn", active.author)
        assertEquals("https://server/cover.jpg", active.coverUrl)
        assertEquals(bookLevel.audioChapters, active.audioChapters)
    }

    @Test
    fun activeBookSummaryForActiveFileAdvancesAssetIdentityToTheActiveTrack() {
        val bookLevel = BookSummary(
            libraryId = "lib",
            id = "book-1",
            fileId = "f1",
            title = "The Truth",
            author = "Terry Pratchett",
            format = "mp3",
            mediaKind = MediaKind.AUDIO,
            streamUrl = "https://server/stream/f1",
            audioAssetId = "aud_track_1",
            audioManifestRevision = "manifest-rev-1"
        )
        val files = listOf(
            fileWithAsset("f1", "aud_track_1"),
            fileWithAsset("f2", "aud_track_2")
        )

        val active = activeBookSummaryForActiveFile(bookLevel, files, "f2")

        assertEquals("f2", active.fileId)
        assertEquals("aud_track_2", active.audioAssetId)
        assertEquals("manifest-rev-1", active.audioManifestRevision)
    }

    @Test
    fun activeBookSummaryForActiveFileUsesTheActiveAudioCoverAndAspectRatio() {
        val bookLevel = BookSummary(
            libraryId = "lib",
            id = "book-1",
            fileId = "f1",
            title = "Mixed format book",
            author = "Author",
            format = "epub",
            mediaKind = MediaKind.AUDIO,
            coverUrl = "https://server/portrait.jpg",
            coverAspectRatio = CoverAspectRatio.PORTRAIT
        )
        val audioFile = file("f2", "https://server/stream/f2").copy(
            book = file("f2", "https://server/stream/f2").book.copy(
                coverUrl = "https://server/portrait.jpg",
                audiobookCoverUrl = "https://server/square-audio.jpg",
                coverAspectRatio = CoverAspectRatio.PORTRAIT
            )
        )

        val active = activeBookSummaryForActiveFile(bookLevel, listOf(audioFile), "f2")

        assertEquals("https://server/square-audio.jpg", active.audiobookCoverUrl)
        assertEquals(CoverAspectRatio.SQUARE, active.coverAspectRatio)
    }

    private fun fileWithAsset(id: String, assetId: String): BookFileOption {
        val base = file(id, "https://server/stream/$id")
        return base.copy(
            audioAssetId = assetId,
            audioManifestRevision = "manifest-rev-1",
            book = base.book.copy(
                audioAssetId = assetId,
                audioManifestRevision = "manifest-rev-1"
            )
        )
    }

    @Test
    fun activeBookSummaryForActiveFileFallsBackToBookWhenFileIdUnknown() {
        val bookLevel = file("f1", "https://server/stream/f1").book
        val files = listOf(file("f1", "https://server/stream/f1"))

        val active = activeBookSummaryForActiveFile(bookLevel, files, "unknown-file")

        assertEquals(bookLevel, active)
    }

    @Test
    fun absoluteProgressPercentDerivesPercentFromAbsolutePositionAndAggregateDuration() {
        assertEquals(50.0f, absoluteProgressPercent(150_000L, 300_000L))
        assertEquals(100.0f, absoluteProgressPercent(999_000L, 300_000L))
        assertEquals(0.0f, absoluteProgressPercent(-10L, 300_000L))
        assertNull(absoluteProgressPercent(100L, 0L))
    }

    @Test
    fun chapterProgressPercentUsesTheCurrentChapterDuration() {
        assertEquals(25.0f, chapterProgressPercent(30_000L, 120_000L))
        assertEquals(100.0f, chapterProgressPercent(150_000L, 120_000L))
        assertNull(chapterProgressPercent(30_000L, 0L))
    }

    @Test
    fun supportedAudioExtensionsMapToReadiumMediaTypes() {
        assertEquals(MediaType.MP4, readiumAudioMediaType("book.m4b"))
        assertEquals(MediaType.MP4, readiumAudioMediaType("BOOK.M4A"))
        assertEquals(MediaType.MP4, readiumAudioMediaType("m4b"))
        assertEquals(MediaType.MP4, readiumAudioMediaType("audio/x-m4b"))
        assertEquals(MediaType.MP3, readiumAudioMediaType("book.mp3"))
        assertEquals(MediaType.MP3, readiumAudioMediaType("audio/mpeg"))
        assertEquals(MediaType.AAC, readiumAudioMediaType("book.aac"))
        assertEquals(MediaType.AIFF, readiumAudioMediaType("book.aiff"))
        assertEquals(MediaType.FLAC, readiumAudioMediaType("book.flac"))
        assertEquals(MediaType.OGG, readiumAudioMediaType("book.ogg"))
        assertEquals(MediaType.OPUS, readiumAudioMediaType("book.opus"))
        assertEquals(MediaType.WAV, readiumAudioMediaType("book.wav"))
        assertEquals(MediaType.WEBM_AUDIO, readiumAudioMediaType("book.webm"))
    }

    @Test
    fun nonAudioExtensionsAreRejected() {
        assertNull(readiumAudioMediaType("book.epub"))
        assertNull(readiumAudioMediaType("book.cbz"))
        assertNull(readiumAudioMediaType("book.pdf"))
        assertNull(readiumAudioMediaType("book"))
    }

    @Test
    fun remoteAudioExtensionsMapToMedia3MimeTypes() {
        assertEquals(MimeTypes.AUDIO_MP4, media3AudioMimeType("book.m4b"))
        assertEquals(MimeTypes.AUDIO_MP4, media3AudioMimeType("BOOK.M4A"))
        assertEquals(MimeTypes.AUDIO_MPEG, media3AudioMimeType("book.mp3"))
        assertEquals(MimeTypes.AUDIO_FLAC, media3AudioMimeType("book.flac"))
        assertEquals(MimeTypes.AUDIO_OGG, media3AudioMimeType("book.ogg"))
        assertEquals(MimeTypes.AUDIO_OPUS, media3AudioMimeType("book.opus"))
        assertNull(media3AudioMimeType("book.epub"))
    }

    @Test
    fun localAudiobookFilesBuildMediaSpecsWithoutRemoteStreams() {
        val localFile = Files.createTempFile("audiobook", ".mp3").toFile()
        try {
            val book = BookSummary(
                libraryId = "library-1",
                id = "book-1",
                fileId = "file-1",
                title = "Local audiobook",
                format = "audio/mpeg",
                mediaKind = MediaKind.AUDIO,
                localPath = localFile.absolutePath,
                streamUrl = null
            )

            val specs = buildAudiobookMediaItemSpecs(
                listOf(BookFileOption(book = book, filename = "chapter.mp3", role = "content"))
            )

            assertEquals(1, specs.size)
            assertEquals("file-1", specs.single().fileId)
            assertEquals(localFile.absolutePath, specs.single().localPath)
        } finally {
            localFile.delete()
        }
    }

    @Test
    fun audiobookCustomLayoutExposesTenSecondBackAndThirtySecondForwardSeeking() {
        val preferences = audiobookMediaButtonPreferences()

        assertEquals(2, preferences.size)
        assertEquals(CommandButton.ICON_SKIP_BACK_10, preferences[0].icon)
        assertEquals(AUDIO_SEEK_BACK_SESSION_ACTION, preferences[0].sessionCommand?.customAction)
        assertEquals(CommandButton.ICON_SKIP_FORWARD_30, preferences[1].icon)
        assertEquals(AUDIO_SEEK_FORWARD_SESSION_ACTION, preferences[1].sessionCommand?.customAction)
        assertEquals(10_000L, AUDIO_SEEK_BACK_INCREMENT_MS)
        assertEquals(30_000L, AUDIO_SEEK_FORWARD_INCREMENT_MS)
    }

    @Test
    fun readiumEngineUsesTheSameTimedSeekIncrements() {
        val configuration = audiobookReadiumEngineConfiguration()

        assertEquals(10.seconds, configuration.seekBackwardIncrement)
        assertEquals(30.seconds, configuration.seekForwardIncrement)
    }

    @Test
    fun audiobookChapterBoundsUseTheNextChapterOrTotalDuration() {
        val chapters = listOf(
            AudiobookChapter("Opening", 0L),
            AudiobookChapter("Middle", 100_000L),
            AudiobookChapter("Ending", 250_000L)
        )

        assertEquals(100_000L to 250_000L, audiobookChapterBounds(chapters, 150_000L, 400_000L))
        assertEquals(250_000L to 400_000L, audiobookChapterBounds(chapters, 300_000L, 400_000L))
        assertEquals(250_000L, audiobookChapterEndMs(chapters, 150_000L))
        assertEquals(null, audiobookChapterEndMs(chapters, 300_000L))
    }

    @Test
    fun audiobookChapterAtDurationHasNoSeekableRange() {
        assertEquals(
            null,
            audiobookChapterBounds(
                listOf(AudiobookChapter("Opening", 0L), AudiobookChapter("End", 500L)),
                positionMs = 500L,
                totalDurationMs = 500L
            )
        )
    }

    @Test
    fun audiobookChapterBoundsRejectUnknownDuration() {
        assertEquals(
            null,
            audiobookChapterBounds(
                listOf(AudiobookChapter("Opening", 0L)),
                positionMs = 0L,
                totalDurationMs = 0L
            )
        )
    }
}
