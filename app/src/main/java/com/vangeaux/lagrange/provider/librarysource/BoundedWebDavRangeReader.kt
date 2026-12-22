package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.provider.webdav.WebDavRangeResponse
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.ClosedChannelException
import java.nio.channels.NonWritableChannelException
import java.nio.channels.SeekableByteChannel
import java.util.LinkedHashMap
import kotlin.math.min

/** Random-access reader that never permits cumulative range reads to cover the complete remote file. */
internal class BoundedWebDavRangeReader(
    private val readRange: (Long, Int) -> WebDavRangeResponse,
    blockSize: Int = DEFAULT_BLOCK_SIZE,
    private val maxBytesForFile: (Long) -> Long = ::defaultRangeBudget,
    cacheBlockCount: Int = DEFAULT_CACHE_BLOCK_COUNT
) : SeekableByteChannel {
    private val blockSize: Int
    private val cacheBlockCount: Int
    private val cachedBlocks = object : LinkedHashMap<Long, ByteArray>(cacheBlockCount.coerceAtLeast(1), 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ByteArray>?): Boolean =
            size > this@BoundedWebDavRangeReader.cacheBlockCount
    }

    private var open = true
    private var currentPosition = 0L
    private var fetchedBytes = 0L
    private val byteBudget: Long
    private val fileLength: Long

    init {
        require(blockSize in 1..MAX_RANGE_BYTES) { "The WebDAV range block size is outside the allowed limit." }
        require(cacheBlockCount > 0) { "The WebDAV range cache must retain at least one block." }
        this.cacheBlockCount = cacheBlockCount

        val probe = readRange(0L, 1)
        validateRange(probe, start = 0L, expectedLength = 1, expectedTotalLength = null)
        fileLength = probe.totalLength
        byteBudget = maxBytesForFile(fileLength).coerceAtMost(MAX_TOTAL_RANGE_BYTES)
        if (byteBudget <= 0L || byteBudget >= fileLength) {
            throw IOException("The WebDAV range budget cannot guarantee a partial-file read.")
        }
        fetchedBytes = probe.bytes.size.toLong()
        this.blockSize = min(blockSize, (byteBudget - fetchedBytes).coerceAtLeast(1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    }

    override fun read(dst: ByteBuffer): Int {
        ensureOpen()
        if (!dst.hasRemaining()) return 0
        if (currentPosition >= fileLength) return -1

        val withinBlock = (currentPosition % blockSize).toInt()
        val requestLength = minOf(dst.remaining(), blockSize - withinBlock)
        val bytes = readAt(currentPosition, requestLength)
        if (bytes.isEmpty()) return -1
        dst.put(bytes)
        currentPosition += bytes.size
        return bytes.size
    }

    /** Reads a bounded slice without changing this channel's cursor. */
    fun readAt(start: Long, length: Int): ByteArray {
        ensureOpen()
        require(start >= 0L) { "The WebDAV range start must not be negative." }
        require(length >= 0) { "The WebDAV range length must not be negative." }
        if (length == 0 || start >= fileLength) return ByteArray(0)

        val resultLength = min(length.toLong(), fileLength - start).toInt()
        val result = ByteArray(resultLength)
        var copied = 0
        while (copied < resultLength) {
            val position = start + copied
            val blockStart = (position / blockSize) * blockSize
            val block = cachedBlocks[blockStart] ?: fetchBlock(blockStart)
            val offsetInBlock = (position - blockStart).toInt()
            if (offsetInBlock !in block.indices) {
                throw IOException("The WebDAV range cache did not contain the requested byte.")
            }
            val count = minOf(block.size - offsetInBlock, resultLength - copied)
            System.arraycopy(block, offsetInBlock, result, copied, count)
            copied += count
        }
        return result
    }

    override fun position(): Long {
        ensureOpen()
        return currentPosition
    }

    override fun position(newPosition: Long): SeekableByteChannel {
        ensureOpen()
        require(newPosition >= 0L) { "The WebDAV reader position must not be negative." }
        currentPosition = newPosition
        return this
    }

    override fun size(): Long {
        ensureOpen()
        return fileLength
    }

    override fun write(src: ByteBuffer): Int = throw NonWritableChannelException()

    override fun truncate(size: Long): SeekableByteChannel = throw NonWritableChannelException()

    override fun isOpen(): Boolean = open

    override fun close() {
        open = false
        cachedBlocks.clear()
    }

    private fun fetchBlock(blockStart: Long): ByteArray {
        val requestLength = min(blockSize.toLong(), fileLength - blockStart).toInt()
        if (requestLength <= 0) throw IOException("The WebDAV range position is outside the remote file.")
        if (fetchedBytes > byteBudget - requestLength) {
            throw IOException("The WebDAV cover range-read budget was exceeded.")
        }

        val response = readRange(blockStart, requestLength)
        validateRange(response, blockStart, requestLength, fileLength)
        fetchedBytes += response.bytes.size.toLong()
        cachedBlocks[blockStart] = response.bytes
        return response.bytes
    }

    private fun validateRange(
        response: WebDavRangeResponse,
        start: Long,
        expectedLength: Int,
        expectedTotalLength: Long?
    ) {
        val endInclusive = try {
            Math.addExact(start, expectedLength.toLong() - 1L)
        } catch (_: ArithmeticException) {
            throw IOException("The WebDAV range is outside the supported limit.")
        }
        if (response.start != start || response.endInclusive != endInclusive ||
            response.bytes.size != expectedLength || response.totalLength <= endInclusive ||
            (expectedTotalLength != null && response.totalLength != expectedTotalLength)
        ) {
            throw IOException("The WebDAV server returned inconsistent range metadata.")
        }
    }

    private fun ensureOpen() {
        if (!open) throw ClosedChannelException()
    }

    private companion object {
        const val DEFAULT_BLOCK_SIZE = 64 * 1024
        const val DEFAULT_CACHE_BLOCK_COUNT = 16
        const val MAX_RANGE_BYTES = 1024 * 1024
        const val MAX_TOTAL_RANGE_BYTES = 16L * 1024L * 1024L

        fun defaultRangeBudget(fileLength: Long): Long =
            min(MAX_TOTAL_RANGE_BYTES, (fileLength / 2L).coerceAtLeast(1L))
    }
}
