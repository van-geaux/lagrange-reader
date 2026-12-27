package com.vangeaux.lagrange.provider.librarysource

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.vangeaux.lagrange.LocalDownloadAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets

private fun String?.toPositiveIndex(): Double? = this?.trim()?.toDoubleOrNull()
    ?.takeIf { it.isFinite() && it > 0.0 }

/** Reads local-only series metadata without creating copies of the selected local files. */
internal class LocalEmbeddedLibraryMetadataReader(
    private val openInput: (String) -> InputStream,
    private val readAudioMetadata: (String) -> EmbeddedLibraryMetadata? = { null }
) {
    constructor(context: Context) : this(
        openInput = { LocalDownloadAccess(context).openInput(it) },
        readAudioMetadata = { locator ->
            val retriever = MediaMetadataRetriever()
            try {
                if (locator.startsWith("content://", ignoreCase = true)) {
                    retriever.setDataSource(context, Uri.parse(locator))
                } else {
                    retriever.setDataSource(locator)
                }
                val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.trim()?.takeIf(String::isNotEmpty)
                val disc = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
                    ?.substringBefore('/')?.toPositiveIndex()
                EmbeddedLibraryMetadata(album, disc)
                    .takeIf { !it.seriesName.isNullOrBlank() || it.seriesIndex != null }
            } finally {
                retriever.release()
            }
        }
    )

    suspend fun read(source: LibrarySource, entry: LibraryStorageEntry): EmbeddedLibraryMetadata? =
        withContext(Dispatchers.IO) {
            if (source.kind != LibrarySourceKind.LOCAL_FOLDER || entry.isDirectory) return@withContext null
            val extension = entry.name.substringAfterLast('.', "").lowercase()
            runCatching {
                when (extension) {
                    "epub", "kepub" -> openInput(entry.locator).use(::readEpub)
                    "cbz" -> openInput(entry.locator).use(::readComicInfo)
                    "mp3", "m4a", "m4b", "aac", "flac", "wav", "ogg", "opus", "oga" ->
                        readAudioMetadata(entry.locator)
                    else -> null
                }
            }.getOrNull()
        }

    @Suppress("DEPRECATION")
    private fun readEpub(input: InputStream): EmbeddedLibraryMetadata? =
        ZipArchiveInputStream(input).use { zip ->
            var entryCount = 0
            var opfPath: String? = null
            while (true) {
                val entry = zip.getNextZipEntry() ?: break
                if (++entryCount > MAX_ARCHIVE_ENTRIES) return null
                when {
                    entry.name == "META-INF/container.xml" -> {
                        val container = readBounded(zip, MAX_XML_BYTES).toString(StandardCharsets.UTF_8)
                        opfPath = Regex("<rootfile\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(container)
                            .mapNotNull { tag ->
                                Regex("\\bfull-path\\s*=\\s*(['\"])(.*?)\\1", RegexOption.IGNORE_CASE)
                                    .find(tag.value)?.groupValues?.get(2)
                            }
                            .firstOrNull()
                    }
                    opfPath != null && entry.name == opfPath ->
                        return parseOpf(readBounded(zip, MAX_XML_BYTES))
                }
            }
            null
        }

    private fun parseOpf(bytes: ByteArray): EmbeddedLibraryMetadata? {
        val parser = XmlPullParserFactory.newInstance().newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(bytes.inputStream(), "UTF-8")
        }
        data class Collection(val id: String, val name: String)
        val collections = mutableListOf<Collection>()
        val collectionTypes = mutableMapOf<String, String>()
        val collectionPositions = mutableMapOf<String, Double>()
        var calibreSeries: String? = null
        var calibreIndex: Double? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                val tag = parser.name.substringAfter(':')
                val property = parser.getAttributeValue(null, "property")
                val refines = parser.getAttributeValue(null, "refines")?.removePrefix("#")
                if (tag.equals("meta", true)) {
                    val name = parser.getAttributeValue(null, "name")
                    val content = parser.getAttributeValue(null, "content")
                    when (name?.lowercase()) {
                        "calibre:series" -> calibreSeries = content?.trim()?.takeIf(String::isNotEmpty)
                        "calibre:series_index" -> calibreIndex = content.toPositiveIndex()
                    }
                    when (property?.lowercase()) {
                        "belongs-to-collection" -> {
                            val collectionId = parser.getAttributeValue(null, "id").orEmpty()
                            val value = parser.nextText().trim()
                            if (value.isNotEmpty()) collections += Collection(collectionId, value)
                        }
                        "collection-type" -> {
                            val value = parser.nextText().trim()
                            if (refines != null && value.isNotEmpty()) collectionTypes[refines] = value
                        }
                        "group-position" -> {
                            val value = parser.nextText().trim().toPositiveIndex()
                            if (refines != null && value != null) collectionPositions[refines] = value
                        }
                    }
                }
            }
            event = parser.next()
        }
        val selected = collections.firstOrNull { collection ->
            collectionTypes[collection.id]?.equals("series", ignoreCase = true) == true
        } ?: collections.firstOrNull()
        val id = selected?.id
        return EmbeddedLibraryMetadata(
            seriesName = selected?.name ?: calibreSeries,
            seriesIndex = id?.let(collectionPositions::get) ?: calibreIndex
        ).takeIf { !it.seriesName.isNullOrBlank() || it.seriesIndex != null }
    }

    @Suppress("DEPRECATION")
    private fun readComicInfo(input: InputStream): EmbeddedLibraryMetadata? =
        ZipArchiveInputStream(input).use { zip ->
            var entryCount = 0
            while (true) {
                val entry = zip.getNextZipEntry() ?: break
                if (++entryCount > MAX_ARCHIVE_ENTRIES) return null
                if (!entry.isDirectory && entry.name.substringAfterLast('/').equals("ComicInfo.xml", true)) {
                    return parseComicInfo(readBounded(zip, MAX_XML_BYTES))
                }
            }
            null
        }

    private fun parseComicInfo(bytes: ByteArray): EmbeddedLibraryMetadata? {
        val parser = XmlPullParserFactory.newInstance().newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(bytes.inputStream(), "UTF-8")
        }
        var series: String? = null
        var index: Double? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name.substringAfter(':').lowercase()) {
                    "series" -> series = parser.nextText().trim().takeIf(String::isNotEmpty)
                    "number" -> index = parser.nextText().trim().toPositiveIndex()
                }
            }
            event = parser.next()
        }
        return EmbeddedLibraryMetadata(series, index)
            .takeIf { !it.seriesName.isNullOrBlank() || it.seriesIndex != null }
    }

    private fun readBounded(input: InputStream, limit: Int): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return output.toByteArray()
            total += count
            if (total > limit) throw IOException("Embedded book metadata is too large.")
            output.write(buffer, 0, count)
        }
    }

    private companion object {
        const val MAX_ARCHIVE_ENTRIES = 20_000
        const val MAX_XML_BYTES = 1024 * 1024
    }
}
