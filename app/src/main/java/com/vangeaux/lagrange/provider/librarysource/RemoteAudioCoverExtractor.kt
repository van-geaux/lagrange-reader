package com.vangeaux.lagrange.provider.librarysource

import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import java.io.IOException
import kotlin.math.min

/** Uses Android's positional media reader, backed only by the bounded WebDAV range channel. */
internal object RemoteAudioCoverExtractor {
    private const val MAX_MEDIA_READ_BYTES = 1024 * 1024
    private const val MAX_EMBEDDED_IMAGE_BYTES = 16 * 1024 * 1024

    fun extract(reader: BoundedWebDavRangeReader): ByteArray? {
        val source = object : MediaDataSource() {
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int =
                copyBoundedAudioRange(reader, position, buffer, offset, size)

            override fun getSize(): Long = reader.size()

            override fun close() = reader.close()
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(source)
            retriever.embeddedPicture?.takeIf { it.isNotEmpty() && it.size <= MAX_EMBEDDED_IMAGE_BYTES }
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        } finally {
            runCatching { retriever.release() }
            runCatching { source.close() }
        }
    }
}

internal fun copyBoundedAudioRange(
    reader: BoundedWebDavRangeReader,
    position: Long,
    buffer: ByteArray,
    offset: Int,
    size: Int
): Int {
    if (position < 0L || offset < 0 || size < 0 || offset > buffer.size - size) {
        throw IndexOutOfBoundsException("The media read range is outside the supplied buffer.")
    }
    if (size == 0) return 0
    if (position >= reader.size()) return -1
    val requested = min(size, 1024 * 1024)
    val bytes = reader.readAt(position, requested)
    if (bytes.isEmpty()) return -1
    System.arraycopy(bytes, 0, buffer, offset, bytes.size)
    return bytes.size
}
