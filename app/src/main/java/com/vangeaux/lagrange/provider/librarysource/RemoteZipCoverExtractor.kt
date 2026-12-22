package com.vangeaux.lagrange.provider.librarysource

import com.vangeaux.lagrange.selectLocalCoverEntry
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile as CommonsZipFile

/** Extracts an embedded EPUB/CBZ cover through a bounded seekable channel. */
internal object RemoteZipCoverExtractor {
    private const val MAX_ENTRY_COUNT = 20_000
    private const val MAX_TOTAL_NAME_CHARS = 4 * 1024 * 1024
    private const val MAX_XML_BYTES = 1024 * 1024
    private const val MAX_IMAGE_BYTES = 32 * 1024 * 1024
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

    fun extract(reader: BoundedWebDavRangeReader): ByteArray? = try {
        CommonsZipFile.builder()
            .setSeekableByteChannel(reader)
            .setIgnoreLocalFileHeader(true)
            .get()
            .use { zip ->
                val entriesByName = LinkedHashMap<String, ZipArchiveEntry>()
                var nameChars = 0L
                val entries = zip.entries
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory || !isSafeEntryName(entry.name)) continue
                    nameChars += entry.name.length
                    if (entriesByName.size >= MAX_ENTRY_COUNT || nameChars > MAX_TOTAL_NAME_CHARS) return null
                    if (entriesByName.put(entry.name, entry) != null) return null
                }

                val names = entriesByName.keys.filter { name ->
                    name.substringAfterLast('.', "").lowercase() in imageExtensions ||
                        name == "META-INF/container.xml"
                }
                val selectedName = selectLocalCoverEntry(names) { name ->
                    entriesByName[name]?.let { entry -> readEntry(zip, entry, MAX_XML_BYTES) }
                        ?.toString(StandardCharsets.UTF_8)
                } ?: return null
                val selected = entriesByName[selectedName] ?: return null
                readEntry(zip, selected, MAX_IMAGE_BYTES)
            }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun readEntry(zip: CommonsZipFile, entry: ZipArchiveEntry, maxBytes: Int): ByteArray? {
        if (entry.size > maxBytes) return null
        val input = zip.getInputStream(entry) ?: return null
        return input.use { stream ->
            val initialCapacity = entry.size.takeIf { it in 0L..maxBytes.toLong() }?.toInt() ?: 8192
            val output = ByteArrayOutputStream(initialCapacity)
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                total += count
                if (total > maxBytes) return null
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    }

    private fun isSafeEntryName(name: String): Boolean {
        if (name.isBlank() || '\u0000' in name) return false
        val normalized = name.replace('\\', '/')
        if (normalized.startsWith('/') || Regex("^[A-Za-z]:").containsMatchIn(normalized)) return false
        return normalized.split('/').none { it == ".." || it.isBlank() }
    }
}
