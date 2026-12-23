package com.vangeaux.lagrange.provider.librarysource

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.vangeaux.lagrange.provider.webdav.WebDavClient
import com.vangeaux.lagrange.provider.webdav.WebDavPaths
import com.vangeaux.lagrange.provider.webdav.webDavUrlIsWithinRoot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

internal class LibrarySourceStorageAccess(
    context: Context,
    private val authorizationFor: (String) -> String?,
    private val webDavClient: WebDavClient = WebDavClient()
) : LibrarySourceDirectoryAccess {
    private val appContext = context.applicationContext

    override suspend fun list(source: LibrarySource, relativePath: String): List<LibraryStorageEntry> = withContext(Dispatchers.IO) {
        when (source.kind) {
            LibrarySourceKind.LOCAL_FOLDER -> listLocal(source, relativePath)
            LibrarySourceKind.WEBDAV -> listWebDav(source, relativePath)
        }
    }

    private fun listLocal(source: LibrarySource, relativePath: String): List<LibraryStorageEntry> {
        var directory = DocumentFile.fromTreeUri(appContext, Uri.parse(source.root))
            ?: throw IllegalStateException("The selected folder is no longer available.")
        for (segment in safeLibraryRelativeSegments(relativePath)) {
            directory = directory.findFile(segment)
                ?: throw IllegalStateException("The folder path is no longer available.")
        }
        if (!directory.isDirectory) return emptyList()
        return directory.listFiles().mapNotNull { child ->
            val name = child.name?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            LibraryStorageEntry(
                name = name,
                relativePath = WebDavPaths.join(relativePath, name),
                isDirectory = child.isDirectory,
                locator = child.uri.toString(),
                sizeBytes = child.length().takeIf { it > 0L },
                modifiedAtMillis = child.lastModified().takeIf { it > 0L },
                contentType = child.type
            )
        }.sortedWith(compareByDescending<LibraryStorageEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    private suspend fun listWebDav(source: LibrarySource, relativePath: String): List<LibraryStorageEntry> {
        val safePath = safeLibraryRelativeSegments(relativePath).joinToString("/")
        val folderUrl = WebDavPaths.url(source.root, safePath, folder = true)
        val authorization = authorizationFor(source.rootId)?.takeIf { isSecureWebDavRoot(source.root) }
        return webDavClient.list(folderUrl, authorization, source.root).mapNotNull { entry ->
            if (!librarySourceContainsUrl(source, entry.url)) return@mapNotNull null
            val path = WebDavPaths.join(safePath, entry.name)
            LibraryStorageEntry(
                name = entry.name,
                relativePath = path,
                isDirectory = entry.isFolder,
                locator = entry.url,
                sizeBytes = entry.size,
                modifiedAtMillis = entry.modifiedMillis,
                contentType = entry.contentType
            )
        }.sortedWith(compareByDescending<LibraryStorageEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }
}

internal fun scopedLibrarySourceWebDavUrl(source: LibrarySource, value: String): String? =
    value.takeIf { librarySourceContainsUrl(source, it) }

internal fun librarySourceAuthorizationHeaders(
    sources: List<LibrarySource>,
    url: String,
    authorizationFor: (String) -> String?
): Map<String, String> {
    val matchingSources = sources.filter { librarySourceContainsUrl(it, url) }
    val mostSpecificRootLength = matchingSources.maxOfOrNull { URI(it.root).path.orEmpty().trimEnd('/').length }
        ?: return emptyMap()
    val mostSpecific = matchingSources.filter { URI(it.root).path.orEmpty().trimEnd('/').length == mostSpecificRootLength }
    if (mostSpecific.size != 1) return emptyMap()
    val source = mostSpecific.single()
    val authorization = authorizationFor(source.rootId)?.takeIf { isSecureWebDavRoot(source.root) }
        ?: return emptyMap()
    return mapOf("Authorization" to authorization)
}

internal fun librarySourceContainsUrl(source: LibrarySource, value: String): Boolean =
    source.kind == LibrarySourceKind.WEBDAV && webDavUrlIsWithinRoot(source.root, value)

internal fun safeLibraryRelativeSegments(relativePath: String): List<String> {
    if (relativePath.isBlank()) return emptyList()
    val segments = relativePath.split('/')
    require(segments.all { it.isNotBlank() && it != "." && it != ".." }) { "Invalid folder path." }
    return segments
}
