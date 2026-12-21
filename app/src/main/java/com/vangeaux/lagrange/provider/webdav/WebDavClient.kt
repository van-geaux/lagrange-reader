package com.vangeaux.lagrange.provider.webdav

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
        val scopedAuthorization = scopedWebDavAuthorization(url, authorization, authorizationScopeRoot)
        val request = Request.Builder().url(url)
            .header("Accept", "*/*")
            .apply { scopedAuthorization?.let { header("Authorization", it) } }
            .build()
        destination.parentFile?.mkdirs()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("WebDAV file request failed with HTTP ${response.code}.")
            val body = response.body ?: throw IOException("The WebDAV server returned an empty file response.")
            body.byteStream().use { input -> destination.outputStream().use(input::copyTo) }
        }
    }

    private companion object {
        const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024
        const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/><d:getetag/><d:getcontenttype/></d:prop></d:propfind>"""
    }
}
