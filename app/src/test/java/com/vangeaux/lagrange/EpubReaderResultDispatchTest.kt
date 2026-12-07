package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Test

class EpubReaderResultDispatchTest {
    @Test
    fun `outgoing progress is delivered before adjacent volume handoff`() {
        val progress = ReadiumEpubProgressResult(
            chapterIndex = 4,
            pageIndex = 19,
            pageCount = 20,
            percent = 100f,
            locatorJson = "{\"locations\":{\"progression\":1.0}}"
        )
        val calls = mutableListOf<String>()

        dispatchReadiumEpubReaderResult(
            progress = progress,
            volumeDirection = EpubSeriesVolumeDirection.NEXT,
            reason = ReaderCompletionReason.ADJACENT_VOLUME,
            onProgress = {
                assertEquals(progress, it)
                calls += "progress"
            },
            onAdjacentVolume = { calls += "volume:$it" },
            onFinished = { calls += "finished" }
        )

        assertEquals(listOf("progress", "volume:NEXT"), calls)
    }
}
