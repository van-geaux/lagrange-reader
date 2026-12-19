package com.vangeaux.lagrange

import java.io.File
import java.net.URI
import java.security.MessageDigest

internal sealed interface EpubReaderSource {
    data class Local(val file: File) : EpubReaderSource
    data class Remote(val url: String) : EpubReaderSource
}

internal fun remoteEpubPublicationFingerprint(url: String): String = "remote-sha256:" +
    MessageDigest.getInstance("SHA-256")
        .digest(url.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

internal fun resolveEpubReaderSource(
    localFile: File?,
    remotePublicationUrl: String?
): EpubReaderSource? {
    if (localFile?.isFile == true && localFile.length() > 0L) {
        return EpubReaderSource.Local(localFile)
    }
    val url = remotePublicationUrl ?: return null
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank() || uri.rawUserInfo != null) {
        return null
    }
    return EpubReaderSource.Remote(url)
}
