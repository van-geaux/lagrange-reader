package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.provider.webdav.WebDavRangeResponse
import java.io.IOException
import java.nio.ByteBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BoundedWebDavRangeReaderTest {
    @Test
    fun `reads exact bytes through aligned blocks and reuses cached blocks`() {
        val bytes = ByteArray(12) { it.toByte() }
        val requests = mutableListOf<Pair<Long, Int>>()
        val reader = reader(bytes, requests, budget = 10L)

        assertEquals(12L, reader.size())
        reader.position(2L)
        assertArrayEquals(byteArrayOf(2, 3, 4, 5, 6), reader.readAt(2L, 5))
        assertEquals(2L, reader.position())

        assertArrayEquals(byteArrayOf(3, 4), reader.readAt(3L, 2))
        assertEquals(listOf(0L to 1, 0L to 4, 4L to 4), requests)
    }

    @Test
    fun `fails closed when range byte budget would be exceeded`() {
        val bytes = ByteArray(20) { it.toByte() }
        val requests = mutableListOf<Pair<Long, Int>>()
        val reader = reader(bytes, requests, budget = 4L)

        assertThrows(IOException::class.java) { reader.readAt(4L, 5) }
        assertEquals(listOf(0L to 1, 3L to 3), requests)
    }

    @Test
    fun `rejects a range response whose start does not match the requested offset`() {
        val bytes = ByteArray(12) { it.toByte() }
        val reader = BoundedWebDavRangeReader(
            readRange = { start, length ->
                if (start == 0L && length == 1) {
                    WebDavRangeResponse(0L, 0L, bytes.size.toLong(), byteArrayOf(bytes[0]))
                } else {
                    WebDavRangeResponse(start + 1L, start + length, bytes.size.toLong(), ByteArray(length))
                }
            },
            blockSize = 4,
            maxBytesForFile = { 10L }
        )

        reader.position(4L)
        assertThrows(IOException::class.java) { reader.read(ByteBuffer.allocate(1)) }
    }

    private fun reader(
        bytes: ByteArray,
        requests: MutableList<Pair<Long, Int>>,
        budget: Long
    ) = BoundedWebDavRangeReader(
        readRange = { start, length ->
            requests += start to length
            val endExclusive = minOf(bytes.size.toLong(), start + length)
            val data = if (start >= endExclusive) ByteArray(0)
            else bytes.copyOfRange(start.toInt(), endExclusive.toInt())
            WebDavRangeResponse(start, start + data.size - 1L, bytes.size.toLong(), data)
        },
        blockSize = 4,
        maxBytesForFile = { budget }
    )
}
