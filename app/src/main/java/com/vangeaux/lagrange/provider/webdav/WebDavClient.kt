package com.vangeaux.lagrange.provider.webdav

import com.vangeaux.lagrange.HttpRequestException
import com.vangeaux.lagrange.newRedirectDisabledOkHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

internal fun scopedWebDavAuthorization(
    url: String,
    authorization: String?,
    scopeRoot: String?
): String? {
    if (authorization.isNullOrBlank() || scopeRoot.isNullOrBlank()) return null
    if (scopeRoot.toHttpUrlOrNull()?.isHttps != true) return null
    return authorization.takeIf { webDavUrlIsWithinRoot(scopeRoot, url) }
}

internal fun scopedWebDavRedirectAuthorization(
    url: String,
    authorization: String?,
    scopeRoot: String?
): String? {
    val target = url.toHttpUrlOrNull() ?: return null
    if (target.username.isNotEmpty() || target.password.isNotEmpty() || target.fragment != null) return null
    val targetWithoutQuery = target.newBuilder().query(null).build().toString()
    return scopedWebDavAuthorization(targetWithoutQuery, authorization, scopeRoot)
}

internal fun safeWebDavRedirectUrl(
    currentUrl: String,
    location: String,
    scopeRoot: String?
): String? {
    val current = currentUrl.toHttpUrlOrNull() ?: return null
    val target = current.resolve(location) ?: return null
    val root = scopeRoot?.toHttpUrlOrNull() ?: return null
    if (target.username.isNotEmpty() || target.password.isNotEmpty() || target.fragment != null) return null
    if (root.username.isNotEmpty() || root.password.isNotEmpty() || root.query != null || root.fragment != null) return null

    val targetWithoutQuery = target.newBuilder().query(null).build().toString()
    val isWithinSourceRoot = webDavUrlIsWithinRoot(scopeRoot, targetWithoutQuery)
    if (root.isHttps && !target.isHttps) return null
    if (!isWithinSourceRoot && !target.isHttps) return null
    return target.toString()
}

internal class WebDavClient(
    private val client: OkHttpClient = newRedirectDisabledOkHttpClient()
) {
    suspend fun list(
        folderUrl: String,
        authorization: String? = null,
        authorizationScopeRoot: String? = null
    ): List<WebDavEntry> = withContext(Dispatchers.IO) {
        val scopedAuthorization = scopedWebDavAuthorization(folderUrl, authorization, authorizationScopeRoot)
        val request = Request.Builder().url(folderUrl).method(
            "PROPFIND",
            PROPFIND_BODY.toRequestBody("application/xml; charset=utf-8".toMediaType())
        ).header("Depth", "1")
            .header("Accept", "application/xml, text/xml")
            .apply { scopedAuthorization?.let { header("Authorization", it) } }
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw WebDavHttpException(response.code)
            val body = response.body ?: throw IOException("The WebDAV server returned an empty response.")
            val xml = body.byteStream().use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_RESPONSE_BYTES) throw IOException("The WebDAV directory response is too large.")
                    output.write(buffer, 0, read)
                }
                output.toString(Charsets.UTF_8.name())
            }
            val requestedPath = java.net.URI(folderUrl).rawPath.orEmpty().trimEnd('/')
            WebDavXml.parseMultistatus(xml, folderUrl)
                .filterNot { it.urlPath.trimEnd('/') == requestedPath }
        }
    }

    suspend fun download(
        url: String,
        destination: File,
        authorization: String? = null,
        authorizationScopeRoot: String? = null
    ): Long = withContext(Dispatchers.IO) {
        val initialUrl = url.toHttpUrlOrNull()
            ?: throw IOException("The WebDAV file URL is invalid.")
        if (initialUrl.username.isNotEmpty() || initialUrl.password.isNotEmpty() || initialUrl.fragment != null) {
            throw IOException("The WebDAV file URL must not contain user information or a fragment.")
        }
        var currentUrl = initialUrl.toString()
        val visitedUrls = mutableSetOf<String>()
        var redirectsFollowed = 0
        destination.parentFile?.mkdirs()

        while (true) {
            if (!visitedUrls.add(currentUrl)) {
                throw IOException("The WebDAV server returned a redirect loop.")
            }
            val scopedAuthorization = if (redirectsFollowed == 0) {
                scopedWebDavAuthorization(currentUrl, authorization, authorizationScopeRoot)
            } else {
                scopedWebDavRedirectAuthorization(currentUrl, authorization, authorizationScopeRoot)
            }
            val request = Request.Builder().url(currentUrl)
                .header("Accept", "*/*")
                .apply { scopedAuthorization?.let { header("Authorization", it) } }
                .build()
            var redirectUrl: String? = null
            var copiedBytes: Long? = null

            client.newCall(request).execute().use { response ->
                if (response.code in REDIRECT_CODES) {
                    if (redirectsFollowed >= MAX_REDIRECTS) {
                        throw HttpRequestException(response.code, "download a WebDAV file")
                    }
                    val location = response.header("Location")
                        ?: throw HttpRequestException(response.code, "download a WebDAV file")
                    redirectUrl = safeWebDavRedirectUrl(
                        response.request.url.toString(),
                        location,
                        authorizationScopeRoot
                    ) ?: throw IOException("The WebDAV server returned an unsafe redirect.")
                } else {
                    if (!response.isSuccessful) {
                        throw HttpRequestException(response.code, "download a WebDAV file")
                    }
                    val body = response.body
                        ?: throw IOException("The WebDAV server returned an empty file response.")
                    copiedBytes = body.byteStream().use { input ->
                        destination.outputStream().use(input::copyTo)
                    }
                }
            }

            val nextUrl = redirectUrl
            if (nextUrl != null) {
                currentUrl = nextUrl
                redirectsFollowed += 1
                continue
            }
            return@withContext copiedBytes
                ?: throw IOException("The WebDAV server did not return a file.")
        }
        @Suppress("UNREACHABLE_CODE")
        0L
    }

    private companion object {
        const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024
        const val MAX_REDIRECTS = 5
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/><d:getetag/><d:getcontenttype/></d:prop></d:propfind>"""
    }
}
