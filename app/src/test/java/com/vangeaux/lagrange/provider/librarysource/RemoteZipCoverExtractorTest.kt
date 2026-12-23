package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.provider.webdav.WebDavRangeResponse
import java.io.ByteArrayOutputStream
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteZipCoverExtractorTest {
    @Test
    fun `extracts the EPUB manifest cover using bounded remote ranges`() {
        val coverBytes = ByteArray(2048) { (it % 251).toByte() }
        val archiveBytes = epubArchive(coverBytes)
        val requests = mutableListOf<Pair<Long, Int>>()
        val reader = rangeReader(archiveBytes, requests)

        val result = RemoteZipCoverExtractor.extract(reader)

        assertNotNull(result)
        assertArrayEquals(coverBytes, result)
        assertTrue(requests.isNotEmpty())
        assertTrue(requests.all { (_, length) -> length <= 64 * 1024 })
        assertTrue(requests.sumOf { it.second.toLong() } < archiveBytes.size.toLong())
    }

    @Test
    fun `returns no cover for malformed input without fetching the complete object`() {
        val archiveBytes = ByteArray(256 * 1024) { (it * 31).toByte() }
        val requests = mutableListOf<Pair<Long, Int>>()
        val reader = rangeReader(archiveBytes, requests)

        assertTrue(RemoteZipCoverExtractor.extract(reader) == null)
        assertTrue(requests.isNotEmpty())
        assertTrue(requests.sumOf { it.second.toLong() } < archiveBytes.size.toLong())
    }

    private fun rangeReader(bytes: ByteArray, requests: MutableList<Pair<Long, Int>>) =
        BoundedWebDavRangeReader(
            readRange = { start, length ->
                requests += start to length
                val endExclusive = minOf(bytes.size.toLong(), start + length)
                val data = bytes.copyOfRange(start.toInt(), endExclusive.toInt())
                WebDavRangeResponse(start, start + data.size - 1L, bytes.size.toLong(), data)
            },
            blockSize = 64 * 1024,
            maxBytesForFile = { it / 2L }
        )

    private fun epubArchive(coverBytes: ByteArray): ByteArray = ByteArrayOutputStream().use { output ->
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write("<container><rootfiles><rootfile full-path=\"OPS/package.opf\"/></rootfiles></container>".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OPS/package.opf"))
            zip.write(
                (
                    "<package><manifest>" +
                        "<item id=\"cover-image\" href=\"images/cover.png\" media-type=\"image/png\" properties=\"cover-image\"/>" +
                        "<item id=\"page-one\" href=\"images/1.png\" media-type=\"image/png\"/>" +
                        "</manifest></package>"
                    ).toByteArray()
            )
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OPS/images/cover.png"))
            zip.write(coverBytes)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OPS/images/1.png"))
            zip.write(ByteArray(1024) { 0x55 })
            zip.closeEntry()
            val padding = ByteArray(400 * 1024).also { Random(42L).nextBytes(it) }
            zip.putNextEntry(ZipEntry("OPS/unrelated.bin"))
            zip.write(padding)
            zip.closeEntry()
        }
        output.toByteArray()
    }
}
