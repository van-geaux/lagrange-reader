package com.vangeaux.lagrange.provider.audiobookshelf

import com.vangeaux.lagrange.normalizeServerUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject

internal data class AudiobookshelfTokens(val accessToken: String, val refreshToken: String)

internal fun audiobookshelfLoginUrl(serverUrl: String): String =
    audiobookshelfRootEndpoint(serverUrl, "/login")

internal fun audiobookshelfStatusUrl(serverUrl: String): String =
    audiobookshelfRootEndpoint(serverUrl, "/status")

internal fun audiobookshelfServerRecognized(payload: String): Boolean = runCatching {
    org.json.JSONObject(payload).optString("app").equals("audiobookshelf", ignoreCase = true)
}.getOrDefault(false)

internal fun audiobookshelfStatusResponseRecognized(statusCode: Int, payload: String): Boolean =
    statusCode in 200..299 && audiobookshelfServerRecognized(payload)

internal fun audiobookshelfRefreshUrl(serverUrl: String): String =
    audiobookshelfRootEndpoint(serverUrl, "/auth/refresh")

internal fun audiobookshelfLoginPayload(username: String, password: String): String =
    JSONObject().put("username", username).put("password", password).toString()

internal fun audiobookshelfRefreshTokenFromHeader(value: String?): String? =
    value?.trim()?.takeIf(String::isNotEmpty)

internal fun audiobookshelfTokens(payload: String): AudiobookshelfTokens? = runCatching {
    val user = JSONObject(payload).optJSONObject("user") ?: return null
    val access = user.optString("accessToken").takeIf(String::isNotBlank) ?: return null
    val refresh = user.optString("refreshToken").takeIf(String::isNotBlank) ?: return null
    AudiobookshelfTokens(access, refresh)
}.getOrNull()

internal fun audiobookshelfRootEndpoint(serverUrl: String, endpoint: String): String {
    val normalized = normalizeServerUrl(serverUrl) ?: return ""
    val base = normalized.toHttpUrlOrNull() ?: return ""
    return base.newBuilder().encodedPath(base.encodedPath.trimEnd('/') + endpoint).build().toString()
}
