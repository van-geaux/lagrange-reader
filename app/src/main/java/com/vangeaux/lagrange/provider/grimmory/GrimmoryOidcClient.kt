package com.vangeaux.lagrange.provider.grimmory

import com.vangeaux.lagrange.BookOrbitOidcCallback
import com.vangeaux.lagrange.BookOrbitOidcProvider
import com.vangeaux.lagrange.BookOrbitOidcState
import com.vangeaux.lagrange.BookOrbitOidcTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

/** Grimmory's public OIDC configuration and server-side authorization-code exchange. */
internal class GrimmoryOidcClient(
    private val client: OkHttpClient,
    private val nowMillis: () -> Long = System::currentTimeMillis
) {
    suspend fun loadProvider(serverUrl: String): BookOrbitOidcProvider? = withContext(Dispatchers.IO) {
        val settings = getJson(grimmoryApiUrl(serverUrl, "/api/v1/public-settings"))
        if (!settings.optBoolean("oidcEnabled")) return@withContext null
        val details = settings.optJSONObject("oidcProviderDetails") ?: return@withContext null
        val clientId = details.optString("clientId").trim().takeIf(String::isNotBlank) ?: return@withContext null
        val issuer = details.optString("issuerUri").trim().trimEnd('/').takeIf(String::isNotBlank) ?: return@withContext null
        val authorizationEndpoint = getJson("$issuer/.well-known/openid-configuration")
            .optString("authorization_endpoint").trim().takeIf(String::isNotBlank) ?: return@withContext null
        BookOrbitOidcProvider(
            slug = PROVIDER_SLUG,
            enabled = true,
            label = details.optString("providerName").trim().ifBlank { "Grimmory SSO" },
            clientId = clientId,
            scopes = details.optString("scopes").trim().ifBlank { DEFAULT_SCOPES },
            authorizationEndpoint = authorizationEndpoint
        )
    }

    suspend fun requestState(serverUrl: String): BookOrbitOidcState = withContext(Dispatchers.IO) {
        val state = getJson(grimmoryApiUrl(serverUrl, "/api/v1/auth/oidc/state"))
            .optString("state").takeIf(String::isNotBlank)
            ?: throw IOException("Grimmory returned an invalid OIDC state.")
        BookOrbitOidcState(state, null)
    }

    suspend fun exchange(
        serverUrl: String,
        transaction: BookOrbitOidcTransaction,
        callback: BookOrbitOidcCallback
    ): GrimmoryTokenSet = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("code", callback.code)
            .put("codeVerifier", transaction.codeVerifier)
            .put("redirectUri", transaction.redirectUri)
            .put("nonce", transaction.nonce)
            .put("state", transaction.state)
            .toString()
        val request = Request.Builder()
            .url(grimmoryApiUrl(serverUrl, "/api/v1/auth/oidc/callback"))
            .header("Accept", "application/json")
            .post(payload.toRequestBody(JSON))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("Grimmory OIDC exchange failed (HTTP ${response.code}).")
            grimmoryTokenSet(body, nowMillis())
                ?: throw IOException("Grimmory returned an invalid OIDC token response.")
        }
    }

    private fun getJson(url: String): JSONObject {
        val request = Request.Builder().url(url).header("Accept", "application/json").get().build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("Grimmory OIDC request failed (HTTP ${response.code}).")
            return JSONObject(body)
        }
    }

    private companion object {
        const val PROVIDER_SLUG = "grimmory"
        const val DEFAULT_SCOPES = "openid profile email groups"
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
