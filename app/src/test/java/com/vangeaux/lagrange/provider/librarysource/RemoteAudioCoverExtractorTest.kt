package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.provider.webdav.WebDavRangeResponse
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RemoteAudioCoverExtractorTest {
    @Test
    fun `media data source bridge copies only requested bounded range bytes`() {
        val bytes = ByteArray(16) { it.toByte() }
        val requests = mutableListOf<Pair<Long, Int>>()
        val reader = BoundedWebDavRangeReader(
            readRange = { start, length ->
                requests += start to length
                val end = minOf(bytes.size.toLong(), start + length)
                val chunk = bytes.copyOfRange(start.toInt(), end.toInt())
                WebDavRangeResponse(start, start + chunk.size - 1L, bytes.size.toLong(), chunk)
            }
        )
        val target = ByteArray(8) { -1 }

        assertEquals(4, copyBoundedAudioRange(reader, position = 2L, buffer = target, offset = 1, size = 4))
        assertArrayEquals(byteArrayOf(-1, 2, 3, 4, 5, -1, -1, -1), target)
        assertEquals(-1, copyBoundedAudioRange(reader, position = 16L, buffer = target, offset = 0, size = 4))
        assertEquals(true, requests.sumOf { it.second } < bytes.size)
        assertThrows(IndexOutOfBoundsException::class.java) {
            copyBoundedAudioRange(reader, position = 0L, buffer = target, offset = 7, size = 2)
        }
    }
}
