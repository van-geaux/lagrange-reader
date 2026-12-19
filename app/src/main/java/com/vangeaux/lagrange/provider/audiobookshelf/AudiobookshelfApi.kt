package com.vangeaux.lagrange.provider.audiobookshelf

import com.vangeaux.lagrange.AuthenticationRequiredException
import com.vangeaux.lagrange.CoverAspectRatio
import com.vangeaux.lagrange.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Base64

internal data class AudiobookshelfLibrary(
    val id: String,
    val name: String,
    val mediaType: String?,
    val coverAspectRatio: CoverAspectRatio = CoverAspectRatio.PORTRAIT
)
internal data class AudiobookshelfPage(
    val items: List<JSONObject>, val total: Int, val page: Int, val limit: Int
)
internal data class AudiobookshelfProgress(
    val id: String?, val durationSeconds: Double?, val progress: Double?, val currentTimeSeconds: Double?,
    val isFinished: Boolean, val ebookLocation: String?, val ebookProgress: Double?, val lastUpdateMillis: Long?
)

internal class AudiobookshelfApi(
    private val client: OkHttpClient,
    private val requestHeaders: suspend (String) -> Map<String, String>,
    private val serverUrl: suspend () -> String?
) {
    suspend fun libraries(): List<AudiobookshelfLibrary> {
        val root = get("/api/libraries")
        val rows = root.optJSONArray("libraries") ?: throw AudiobookshelfContractException("Audiobookshelf library response is missing libraries.")
        return rows.mapObjects("libraries").map { row ->
            AudiobookshelfLibrary(
                id = requiredString(row, "id", "library"),
                name = row.optString("name").trim().ifBlank { "Library" },
                mediaType = row.optString("mediaType").takeIf(String::isNotBlank),
                coverAspectRatio = when (row.optJSONObject("settings")?.optInt("coverAspectRatio", 0)) {
                    1 -> CoverAspectRatio.SQUARE
                    else -> CoverAspectRatio.PORTRAIT
                }
            )
        }
    }

    suspend fun items(
        libraryId: String,
        page: Int,
        pageSize: Int = DEFAULT_PAGE_SIZE,
        sort: String? = null,
        descending: Boolean = false
    ): AudiobookshelfPage {
        require(page >= 0 && pageSize > 0)
        val path = "/api/libraries/${segment(libraryId)}/items"
        val query = mutableMapOf("limit" to pageSize.toString(), "page" to page.toString(), "minified" to "1")
        sort?.takeIf(String::isNotBlank)?.let { query["sort"] = it }
        if (descending) query["desc"] = "1"
        val root = get(path, query)
        return parsePage(root, "results", page, pageSize)
    }

    suspend fun seriesItems(
        libraryId: String,
        seriesId: String,
        page: Int,
        pageSize: Int = DEFAULT_PAGE_SIZE
    ): AudiobookshelfPage {
        require(page >= 0 && pageSize > 0)
        val encodedSeriesId = Base64.getEncoder().encodeToString(seriesId.toByteArray(Charsets.UTF_8))
        val root = get(
            "/api/libraries/${segment(libraryId)}/items",
            mapOf(
                "limit" to pageSize.toString(),
                "page" to page.toString(),
                "minified" to "1",
                "sort" to "sequence",
                "desc" to "0",
                "filter" to "series.$encodedSeriesId"
            )
        )
        return parsePage(root, "results", page, pageSize)
    }

    suspend fun item(itemId: String): JSONObject = get(
        "/api/items/${segment(itemId)}",
        mapOf("expanded" to "1", "include" to "progress")
    )

    suspend fun seriesDetail(libraryId: String, seriesId: String): JSONObject = get(
        "/api/libraries/${segment(libraryId)}/series/${segment(seriesId)}",
        mapOf("include" to "progress")
    )

    suspend fun series(libraryId: String, page: Int, pageSize: Int = DEFAULT_PAGE_SIZE): AudiobookshelfPage {
        require(page >= 0 && pageSize > 0)
        val root = get("/api/libraries/${segment(libraryId)}/series", mapOf("limit" to pageSize.toString(), "page" to page.toString()))
        return parsePage(root, "results", page, pageSize)
    }

    suspend fun itemsInProgress(limit: Int = 25): List<JSONObject> {
        require(limit > 0)
        val root = get("/api/me/items-in-progress", mapOf("limit" to limit.toString()))
        val rows = root.optJSONArray("libraryItems")
            ?: throw AudiobookshelfContractException("Audiobookshelf in-progress response is missing libraryItems.")
        return rows.mapObjects("libraryItems")
    }

    suspend fun progress(itemId: String): AudiobookshelfProgress? {
        val response = request("GET", "/api/me/progress/${segment(itemId)}")
        if (response.first == 404) return null
        checkResponse(response, "load progress")
        return parseProgress(JSONObject(response.second))
    }

    suspend fun saveProgress(itemId: String, payload: JSONObject) {
        val response = request("PATCH", "/api/me/progress/${segment(itemId)}", body = payload.toString())
        checkResponse(response, "save progress")
    }

    suspend fun deleteProgress(progressId: String) {
        val response = request("DELETE", "/api/me/progress/${segment(progressId)}")
        checkResponse(response, "clear progress")
    }

    suspend fun coverBytes(itemId: String): ByteArray? {
        val base = serverUrl() ?: throw AuthenticationRequiredException()
        return imageBytes(audiobookshelfRootEndpoint(base, "/api/items/${segment(itemId)}/cover"))
    }

    suspend fun imageBytes(url: String): ByteArray? {
        val base = serverUrl() ?: throw AuthenticationRequiredException()
        if (!com.vangeaux.lagrange.sameHttpOrigin(url, base)) {
            throw AudiobookshelfContractException("Audiobookshelf image URL is outside the configured server origin.")
        }
        val headers = requestHeaders(url)
        return withContext(Dispatchers.IO) {
            client.newCall(Request.Builder().url(url).apply {
                headers.forEach { (name, value) -> header(name, value) }
            }.get().build()).execute().use { response ->
                if (!response.isSuccessful) {
                    if (response.code == 401 || response.code == 403) throw AuthenticationRequiredException()
                    throw AudiobookshelfHttpException(response.code, "load cover")
                }
                response.body?.bytes()
            }
        }
    }

    private suspend fun get(path: String, query: Map<String, String> = emptyMap()): JSONObject {
        val response = request("GET", path, query)
        checkResponse(response, "read $path")
        return try { JSONObject(response.second) } catch (_: Exception) {
            throw AudiobookshelfContractException("Audiobookshelf returned invalid JSON for $path.")
        }
    }

    private suspend fun request(
        method: String,
        path: String,
        query: Map<String, String> = emptyMap(),
        body: String? = null
    ): Pair<Int, String> {
        val base = serverUrl() ?: throw AuthenticationRequiredException()
        val target = audiobookshelfRootEndpoint(base, path).toHttpUrlOrNull()?.newBuilder()?.apply {
            query.forEach { (key, value) -> addQueryParameter(key, value) }
        }?.build() ?: throw AudiobookshelfContractException("Invalid Audiobookshelf request URL.")
        val headers = requestHeaders(target.toString())
        val builder = Request.Builder().url(target)
        headers.forEach { (name, value) -> builder.header(name, value) }
        when (method) {
            "GET" -> builder.get()
            "DELETE" -> builder.delete()
            "PATCH" -> builder.patch((body ?: "{}").toRequestBody(JSON))
            else -> throw IllegalArgumentException("Unsupported Audiobookshelf method: $method")
        }
        return withContext(Dispatchers.IO) {
            try {
                client.newCall(builder.build()).execute().use { response ->
                    response.code to response.body?.string().orEmpty()
                }
            } catch (error: IOException) {
                throw error
            }
        }
    }

    private fun checkResponse(response: Pair<Int, String>, action: String) {
        when {
            response.first in 200..299 -> Unit
            response.first == 401 || response.first == 403 -> throw AuthenticationRequiredException()
            else -> throw AudiobookshelfHttpException(response.first, action)
        }
    }

    private fun parsePage(root: JSONObject, key: String, requestedPage: Int, requestedLimit: Int): AudiobookshelfPage {
        val rows = root.optJSONArray(key) ?: throw AudiobookshelfContractException("Audiobookshelf page is missing $key.")
        return AudiobookshelfPage(
            items = rows.mapObjects(key),
            total = root.optInt("total", 0).coerceAtLeast(0),
            page = root.optInt("page", requestedPage).coerceAtLeast(0),
            limit = root.optInt("limit", requestedLimit).coerceAtLeast(0)
        )
    }

    private fun parseProgress(root: JSONObject): AudiobookshelfProgress = AudiobookshelfProgress(
        id = root.optString("id").takeIf(String::isNotBlank),
        durationSeconds = root.optDoubleOrNull("duration"),
        progress = root.optDoubleOrNull("progress"),
        currentTimeSeconds = root.optDoubleOrNull("currentTime"),
        isFinished = root.optBoolean("isFinished", false),
        ebookLocation = root.opt("ebookLocation")?.takeUnless { it == JSONObject.NULL }?.toString(),
        ebookProgress = root.optDoubleOrNull("ebookProgress"),
        lastUpdateMillis = root.optLong("lastUpdate", 0L).takeIf { it > 0L }
    )

    private fun segment(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun requiredString(row: JSONObject, field: String, source: String): String =
        row.optString(field).trim().takeIf(String::isNotEmpty)
            ?: throw AudiobookshelfContractException("Audiobookshelf $source entry is missing $field.")

    private fun JSONArray.mapObjects(label: String): List<JSONObject> = buildList {
        for (index in 0 until length()) {
            add(optJSONObject(index) ?: throw AudiobookshelfContractException("Audiobookshelf $label contains an invalid entry at index $index."))
        }
    }

    private fun JSONObject.optDoubleOrNull(key: String): Double? =
        opt(key)?.takeUnless { it == JSONObject.NULL }?.let { value ->
            value.toString().toDoubleOrNull()?.takeIf(Double::isFinite)
        }

    private companion object { const val DEFAULT_PAGE_SIZE = 40; val JSON = "application/json; charset=utf-8".toMediaType() }
}

internal class AudiobookshelfContractException(message: String) : IOException(message)
internal class AudiobookshelfHttpException(val statusCode: Int, action: String) : IOException("Audiobookshelf could not $action (HTTP $statusCode).")
