package com.vangeaux.lagrange.provider.webdav

import java.net.URLDecoder
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

internal object WebDavPaths {
    fun url(baseUrl: String, path: String, folder: Boolean = false): String {
        val base = baseUrl.trim().trimEnd('/')
        val segments = path.trim('/').split('/').filter(String::isNotEmpty)
        val encodedPath = segments.joinToString("/") { encodeSegment(it) }
        val suffix = if (folder) "/" else ""
        return if (encodedPath.isEmpty()) "$base/" else "$base/$encodedPath$suffix"
    }

    fun join(parent: String, child: String): String =
        listOf(parent.trim('/'), child.trim('/'))
            .filter(String::isNotEmpty)
            .joinToString("/")

    fun name(path: String): String = path.trimEnd('/').substringAfterLast('/')

    fun parent(path: String): String = path.trimEnd('/').substringBeforeLast('/', "")

    fun decode(text: String): String =
        URLDecoder.decode(text.replace("+", "%2B"), StandardCharsets.UTF_8.name())

    private fun encodeSegment(segment: String): String =
        URLEncoder.encode(segment, StandardCharsets.UTF_8.name())
            .replace("+", "%20")
            .replace("%7E", "~")
}

internal fun webDavUrlIsWithinRoot(rootUrl: String, candidateUrl: String): Boolean =
    runCatching {
        val root = URI(rootUrl)
        val candidate = URI(candidateUrl)
        val rootPath = root.path.orEmpty().trimEnd('/')
        val candidatePath = candidate.path.orEmpty()
        val safePath = candidatePath.split('/').none { it == "." || it == ".." } &&
            rootPath.split('/').none { it == "." || it == ".." }
        root.scheme.equals(candidate.scheme, true) &&
            root.host.equals(candidate.host, true) &&
            effectiveWebDavPort(root) == effectiveWebDavPort(candidate) &&
            root.userInfo == null && root.query == null && root.fragment == null &&
            candidate.userInfo == null && candidate.query == null && candidate.fragment == null &&
            safePath &&
            (candidatePath == rootPath || rootPath.isEmpty() || candidatePath.startsWith("$rootPath/"))
    }.getOrDefault(false)

private fun effectiveWebDavPort(uri: URI): Int = when {
    uri.port >= 0 -> uri.port
    uri.scheme.equals("https", true) -> 443
    else -> 80
}
