package com.vangeaux.lagrange.provider.librarysource

import java.io.ByteArrayOutputStream
import java.nio.file.Files
import com.vangeaux.lagrange.provider.webdav.WebDavRangeResponse
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteComicCoverExtractorTest {
    @Test
    fun `extracts first supported image from bounded seven zip ranges`() {
        val archive = sevenZipBytes(
            "pages/1.jpg" to byteArrayOf(1),
            "pages/2.png" to byteArrayOf(2),
            "pages/10.jpg" to byteArrayOf(10),
            "notes.txt" to ByteArray(8192) { 7 },
        )
        val reader = boundedReader(archive)

        assertArrayEquals(byteArrayOf(1), RemoteComicCoverExtractor.extract(reader))
    }

    @Test
    fun `returns null for malformed archive without downloading the full object`() {
        val archive = ByteArray(4096) { index -> (index * 31).toByte() }
        val ranges = mutableListOf<Pair<Long, Int>>()
        val reader = BoundedWebDavRangeReader(
            readRange = { start, length ->
                ranges += start to length
                WebDavRangeResponse(start, start + length - 1, archive.size.toLong(), archive.copyOfRange(start.toInt(), start.toInt() + length))
            },
            blockSize = 64,
            maxBytesForFile = { (it * 99L) / 100L },
            cacheBlockCount = 256
        )

        assertNull(RemoteComicCoverExtractor.extract(reader))
        check(ranges.sumOf { it.second.toLong() } < archive.size)
    }

    private fun boundedReader(bytes: ByteArray): BoundedWebDavRangeReader =
        BoundedWebDavRangeReader(
            readRange = { start, length ->
                WebDavRangeResponse(start, start + length - 1, bytes.size.toLong(), bytes.copyOfRange(start.toInt(), start.toInt() + length))
            },
            blockSize = 64,
            maxBytesForFile = { (it * 99L) / 100L },
            cacheBlockCount = 64
        )

    private fun sevenZipBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
        val file = Files.createTempFile("remote-cover", ".7z").toFile()
        SevenZOutputFile(file).use { output ->
            entries.forEach { (name, content) ->
                val entry = SevenZArchiveEntry().apply { this.name = name }
                output.putArchiveEntry(entry)
                output.write(content)
                output.closeArchiveEntry()
            }
        }
        return (file.readBytes() + ByteArray(8192)).also { file.delete() }
    }
}
