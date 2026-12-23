package com.vangeaux.lagrange.provider.librarysource

import com.github.junrar.Archive
import com.github.junrar.io.SeekableReadOnlyByteChannel
import com.github.junrar.volume.Volume
import com.github.junrar.volume.VolumeManager
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.Locale
import org.apache.commons.compress.archivers.sevenz.SevenZFile

/** Extracts one comic cover directly from a bounded remote archive reader. */
internal object RemoteComicCoverExtractor {
    private const val MAX_ENTRY_COUNT = 2_000
    private const val MAX_COVER_BYTES = 32L * 1024L * 1024L
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    private val rar4Signature = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)
    private val rar5Signature = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
    private val sevenZipSignature = byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C)

    fun extract(reader: BoundedWebDavRangeReader): ByteArray? = runCatching {
        val signature = reader.readAt(0L, rar5Signature.size)
        when {
            signature.startsWith(rar4Signature) || signature.startsWith(rar5Signature) -> extractRar(reader)
            signature.copyOf(sevenZipSignature.size).contentEquals(sevenZipSignature) -> extractSevenZip(reader)
            else -> null
        }
    }.getOrNull()

    private fun extractRar(reader: BoundedWebDavRangeReader): ByteArray? {
        val manager = SingleVolumeManager(reader)
        return Archive(manager, null, null).use { archive ->
            if (archive.isEncrypted || archive.fileHeaders.size > MAX_ENTRY_COUNT) return null
            val headers = archive.fileHeaders.filterNot { it.isDirectory }
            headers.forEach { header ->
                if (header.isEncrypted || !isSafeEntryName(header.fileName)) return null
            }
            val name = selectImageName(headers.map { it.fileName }) ?: return null
            val header = headers.first { it.fileName == name }
            archive.getInputStream(header).use { input -> readBounded(input) }
        }
    }

    private fun extractSevenZip(reader: BoundedWebDavRangeReader): ByteArray? {
        return SevenZFile.builder().setSeekableByteChannel(reader).get().use { archive ->
            val entries = archive.entries.toList()
            if (entries.size > MAX_ENTRY_COUNT) return null
            entries.forEach { entry ->
                if (!isSafeEntryName(entry.name)) return null
            }
            val entry = entries.filter { it.hasStream() && !it.isDirectory }
                .mapNotNull { candidate -> candidate.takeIf { isImageName(it.name) } }
                .minWithOrNull(compareByNatural { it.name }) ?: return null
            archive.getInputStream(entry).use { input -> readBounded(input) }
        }
    }

    private fun selectImageName(names: List<String>): String? =
        names.filter(::isImageName).minWithOrNull(::compareNatural)

    private fun isImageName(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.US) in imageExtensions &&
            !name.substringAfterLast('/').startsWith('.')

    private fun isSafeEntryName(name: String): Boolean {
        if (name.isBlank() || name.indexOf('\u0000') >= 0) return false
        val normalized = name.replace('\\', '/')
        if (normalized.startsWith('/') || normalized.contains(':')) return false
        return normalized.split('/').none { it == ".." }
    }

    private fun readBounded(input: java.io.InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return output.toByteArray()
            total += count
            if (total > MAX_COVER_BYTES) throw IOException("The comic cover is too large.")
            output.write(buffer, 0, count)
        }
    }

    private fun compareNatural(left: String, right: String): Int {
        val a = naturalChunks(left)
        val b = naturalChunks(right)
        for (index in 0 until minOf(a.size, b.size)) {
            val x = a[index]
            val y = b[index]
            val result = if (x.first && y.first) {
                x.second.trimStart('0').length.compareTo(y.second.trimStart('0').length)
                    .takeIf { it != 0 } ?: x.second.trimStart('0').compareTo(y.second.trimStart('0'))
            } else x.second.compareTo(y.second)
            if (result != 0) return result
        }
        return a.size.compareTo(b.size)
    }

    private fun naturalChunks(value: String): List<Pair<Boolean, String>> =
        Regex("\\d+|\\D+").findAll(value.lowercase(Locale.US)).map {
            it.value[0].isDigit() to it.value
        }.toList()

    private fun <T> compareByNatural(selector: (T) -> String): Comparator<T> =
        Comparator { left, right -> compareNatural(selector(left), selector(right)) }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean =
        size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }

    private class SingleVolumeManager(private val reader: BoundedWebDavRangeReader) : VolumeManager {
        override fun nextVolume(archive: Archive, lastVolume: Volume?): Volume {
            if (lastVolume != null) throw IOException("Multivolume comic archives are not supported.")
            return ReaderVolume(archive, reader)
        }
    }

    private class ReaderVolume(
        private val archive: Archive,
        private val reader: BoundedWebDavRangeReader
    ) : Volume {
        override fun getChannel(): SeekableReadOnlyByteChannel = JunrarChannel(reader)
        override fun getLength(): Long = reader.size()
        override fun getArchive(): Archive = archive
    }

    private class JunrarChannel(private val reader: BoundedWebDavRangeReader) : SeekableReadOnlyByteChannel {
        override fun getPosition(): Long = reader.position()
        override fun setPosition(position: Long) { reader.position(position) }
        override fun read(): Int {
            val buffer = ByteArray(1)
            return if (read(buffer, 0, 1) < 0) -1 else buffer[0].toInt() and 0xff
        }
        override fun read(buffer: ByteArray, offset: Int, count: Int): Int {
            if (offset < 0 || count < 0 || offset > buffer.size - count) throw IndexOutOfBoundsException()
            if (count == 0) return 0
            return try {
                val target = ByteBuffer.wrap(buffer, offset, count)
                reader.read(target)
            } catch (_: java.nio.channels.ClosedChannelException) {
                -1
            }
        }
        override fun readFully(buffer: ByteArray, count: Int): Int {
            if (count < 0 || count > buffer.size) throw IndexOutOfBoundsException()
            var total = 0
            while (total < count) {
                val read = read(buffer, total, count - total)
                if (read < 0) return total
                total += read
            }
            return total
        }
        override fun close() { /* Archive owns the bounded reader lifetime. */ }
    }
}
