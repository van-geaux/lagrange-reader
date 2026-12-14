package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpubVolumeBoundaryNavigationTest {
    @Test
    fun `forward movement into final resource end requests next volume`() {
        assertEquals(
            EpubSeriesVolumeDirection.NEXT,
            epubVolumeBoundaryDirection(
                previous = EpubVolumeBoundaryPosition(resourceIndex = 2, progression = 0.97),
                current = EpubVolumeBoundaryPosition(resourceIndex = 2, progression = 1.0),
                resourceCount = 3,
                hasPreviousVolume = true,
                hasNextVolume = true
            )
        )
    }

    @Test
    fun `backward movement into first resource start requests previous volume`() {
        assertEquals(
            EpubSeriesVolumeDirection.PREVIOUS,
            epubVolumeBoundaryDirection(
                previous = EpubVolumeBoundaryPosition(resourceIndex = 0, progression = 0.03),
                current = EpubVolumeBoundaryPosition(resourceIndex = 0, progression = 0.0),
                resourceCount = 3,
                hasPreviousVolume = true,
                hasNextVolume = true
            )
        )
    }

    @Test
    fun `opening directly at a boundary does not trigger handoff`() {
        assertNull(
            epubVolumeBoundaryDirection(
                previous = null,
                current = EpubVolumeBoundaryPosition(resourceIndex = 2, progression = 1.0),
                resourceCount = 3,
                hasPreviousVolume = true,
                hasNextVolume = true
            )
        )
    }

    @Test
    fun `movement away from a boundary does not trigger handoff`() {
        assertNull(
            epubVolumeBoundaryDirection(
                previous = EpubVolumeBoundaryPosition(resourceIndex = 2, progression = 1.0),
                current = EpubVolumeBoundaryPosition(resourceIndex = 2, progression = 0.90),
                resourceCount = 3,
                hasPreviousVolume = true,
                hasNextVolume = true
            )
        )
    }

    @Test
    fun `jumping to final resource end does not trigger volume handoff`() {
        assertNull(
            epubVolumeBoundaryDirection(
                previous = EpubVolumeBoundaryPosition(resourceIndex = 1, progression = 0.75),
                current = EpubVolumeBoundaryPosition(resourceIndex = 2, progression = 1.0),
                resourceCount = 3,
                hasPreviousVolume = true,
                hasNextVolume = true
            )
        )
    }

    @Test
    fun `jumping within final resource to its end does not trigger volume handoff`() {
        assertNull(
            epubVolumeBoundaryDirection(
                previous = EpubVolumeBoundaryPosition(resourceIndex = 2, progression = 0.70),
                current = EpubVolumeBoundaryPosition(resourceIndex = 2, progression = 1.0),
                resourceCount = 3,
                hasPreviousVolume = true,
                hasNextVolume = true
            )
        )
    }

    @Test
    fun `jumping to first resource start does not trigger volume handoff`() {
        assertNull(
            epubVolumeBoundaryDirection(
                previous = EpubVolumeBoundaryPosition(resourceIndex = 1, progression = 0.25),
                current = EpubVolumeBoundaryPosition(resourceIndex = 0, progression = 0.0),
                resourceCount = 3,
                hasPreviousVolume = true,
                hasNextVolume = true
            )
        )
    }

    @Test
    fun `jumping within first resource to its start does not trigger volume handoff`() {
        assertNull(
            epubVolumeBoundaryDirection(
                previous = EpubVolumeBoundaryPosition(resourceIndex = 0, progression = 0.30),
                current = EpubVolumeBoundaryPosition(resourceIndex = 0, progression = 0.0),
                resourceCount = 3,
                hasPreviousVolume = true,
                hasNextVolume = true
            )
        )
    }

    @Test
    fun `adjacent epub volume must remain in the current library`() {
        val current = BookSummary(
            libraryId = "library-a",
            id = "current",
            fileId = "current-file",
            title = "Current",
            mediaKind = MediaKind.EPUB,
            seriesId = "series",
            seriesIndex = 2.0
        )
        val crossLibraryPrevious = current.copy(
            libraryId = "library-b",
            id = "other-library-previous",
            fileId = "other-library-file",
            seriesIndex = 1.0
        )
        val next = current.copy(
            id = "next",
            fileId = "next-file",
            seriesIndex = 3.0
        )

        assertNull(
            adjacentEpubSeriesVolume(
                current,
                listOf(current, crossLibraryPrevious),
                EpubSeriesVolumeDirection.PREVIOUS
            )
        )
        assertEquals(
            next,
            adjacentEpubSeriesVolume(current, listOf(current, crossLibraryPrevious, next), EpubSeriesVolumeDirection.NEXT)
        )
    }

    @Test
    fun `missing adjacent volume disables its boundary handoff`() {
        assertNull(
            epubVolumeBoundaryDirection(
                previous = EpubVolumeBoundaryPosition(resourceIndex = 2, progression = 0.90),
                current = EpubVolumeBoundaryPosition(resourceIndex = 2, progression = 1.0),
                resourceCount = 3,
                hasPreviousVolume = false,
                hasNextVolume = false
            )
        )
    }
}
