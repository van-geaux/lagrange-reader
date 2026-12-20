package com.vangeaux.lagrange.provider.audiobookshelf

import com.vangeaux.lagrange.AuthenticationRequiredException
import com.vangeaux.lagrange.BookOrbitOidcCallback
import com.vangeaux.lagrange.BookOrbitOidcProvider
import com.vangeaux.lagrange.BookOrbitOidcTransaction
import com.vangeaux.lagrange.UserFacingException
import com.vangeaux.lagrange.normalizeServerUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Audiobookshelf owns the OIDC exchange; Lagrange supplies a mobile redirect and PKCE verifier. */
internal class AudiobookshelfOidcClient(
    client: OkHttpClient,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val random: SecureRandom = SecureRandom()
) {
    private val noRedirectClient = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun loadProviders(serverUrl: String, displayLabel: String): List<BookOrbitOidcProvider> = withContext(Dispatchers.IO) {
        val base = normalizedBase(serverUrl)
        val request = Request.Builder()
            .url(audiobookshelfStatusUrl(base))
            .header("Accept", "application/json")
            .get()
            .build()
        noRedirectClient.newCall(request).execute().use { response ->
            val payload = response.body?.string().orEmpty()
            if (!audiobookshelfStatusResponseRecognized(response.code, payload) ||
                "openid" !in audiobookshelfAuthMethods(payload)
            ) {
                return@withContext emptyList()
            }
            listOf(
                BookOrbitOidcProvider(
                    slug = PROVIDER_SLUG,
                    enabled = true,
                    label = displayLabel,
                    clientId = "",
                    scopes = "",
                    authorizationEndpoint = null
                )
            )
        }
    }

    suspend fun createTransaction(
        serverUrl: String,
        provider: BookOrbitOidcProvider,
        profileId: String?
    ): BookOrbitOidcTransaction = withContext(Dispatchers.IO) {
        if (provider.slug != PROVIDER_SLUG || !provider.enabled) throw AuthenticationRequiredException()
        val base = normalizedBase(serverUrl)
        val redirectUri = MOBILE_REDIRECT_URI
        val codeVerifier = randomUrlSafe(VERIFIER_BYTES)
        val state = randomUrlSafe(STATE_BYTES)
        val challenge = codeChallenge(codeVerifier)
        val startUrl = endpointUrl(base, "/auth/openid")!!.newBuilder()
            .addQueryParameter("response_type", "code")
            .addQueryParameter("redirect_uri", redirectUri)
            .addQueryParameter("code_challenge", challenge)
            .addQueryParameter("code_challenge_method", "S256")
            .addQueryParameter("state", state)
            .build()
        val request = Request.Builder()
            .url(startUrl)
            .header("Accept", "text/html,application/json")
            .get()
            .build()
        val response = noRedirectClient.newCall(request).execute()
        response.use {
            if (response.code == 400) {
                val body = response.body?.string().orEmpty()
                throw UserFacingException(
                    if (body.contains("redirect_uri", ignoreCase = true)) {
                        "Audiobookshelf rejected Lagrange's mobile redirect URI. Add $MOBILE_REDIRECT_URI under Settings → Authentication → OpenID Connect → Allowed Mobile Redirect URIs."
                    } else {
                        "Audiobookshelf could not start SSO sign-in (HTTP 400). Check the server's OpenID Connect settings."
                    }
                )
            }
            if (!response.isRedirect) {
                throw UserFacingException("Audiobookshelf could not start SSO sign-in (HTTP ${response.code}).")
            }
            val authorizationUrl = response.header("Location")
                ?.let { location -> response.request.url.resolve(location) }
                ?.takeIf { it.scheme == "https" || it.scheme == "http" }
                ?.toString()
                ?: throw UserFacingException("Audiobookshelf returned an invalid SSO authorization URL.")
            val cookies = response.headers("Set-Cookie")
                .mapNotNull { Cookie.parse(request.url, it) }
                .associateBy { cookie -> cookie.name }
            val sessionCookie = cookies[SESSION_COOKIE_NAME]
            val authMethodCookie = cookies[AUTH_METHOD_COOKIE]
            if (sessionCookie == null || authMethodCookie?.value != MOBILE_AUTH_METHOD) {
                throw UserFacingException("Audiobookshelf did not create a mobile sign-in session. Retry SSO or check the server configuration.")
            }
            val cookieHeader = listOf(sessionCookie, authMethodCookie)
                .joinToString("; ") { "${it.name}=${it.value}" }
            BookOrbitOidcTransaction(
                provider = provider,
                serverUrl = base,
                redirectUri = redirectUri,
                state = state,
                nonce = "",
                codeVerifier = codeVerifier,
                authorizationUrl = authorizationUrl,
                createdAtMillis = nowMillis(),
                profileId = profileId,
                sessionCookieHeader = cookieHeader
            )
        }
    }

    suspend fun exchange(
        serverUrl: String,
        transaction: BookOrbitOidcTransaction,
        callback: BookOrbitOidcCallback
    ): AudiobookshelfTokens = withContext(Dispatchers.IO) {
        val base = normalizedBase(serverUrl)
        if (transaction.provider.slug != PROVIDER_SLUG ||
            normalizeServerUrl(transaction.serverUrl) != base ||
            transaction.redirectUri != MOBILE_REDIRECT_URI ||
            callback.state != transaction.state
        ) {
            throw AuthenticationRequiredException()
        }
        val cookieHeader = transaction.sessionCookieHeader?.takeIf(String::isNotBlank)
            ?: throw AuthenticationRequiredException()
        val callbackUrl = endpointUrl(base, "/auth/openid/callback")!!.newBuilder()
            .addQueryParameter("code", callback.code)
            .addQueryParameter("state", callback.state)
            .addQueryParameter("code_verifier", transaction.codeVerifier)
            .build()
        val request = Request.Builder()
            .url(callbackUrl)
            .header("Accept", "application/json")
            .header("Cookie", cookieHeader)
            .get()
            .build()
        noRedirectClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw UserFacingException("Audiobookshelf SSO token exchange failed (HTTP ${response.code}).")
            }
            audiobookshelfTokens(body)
                ?: throw UserFacingException("Audiobookshelf returned an invalid SSO token response.")
        }
    }

    private fun normalizedBase(serverUrl: String): String = normalizeServerUrl(serverUrl)
        ?: throw UserFacingException("Enter a valid Audiobookshelf server URL.")

    private fun endpointUrl(serverUrl: String, endpoint: String): HttpUrl? =
        audiobookshelfRootEndpoint(serverUrl, endpoint).toHttpUrlOrNull()

    private fun randomUrlSafe(size: Int): String = ByteArray(size).also(random::nextBytes)
        .let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }

    private fun codeChallenge(verifier: String): String = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    private companion object {
        const val PROVIDER_SLUG = "audiobookshelf"
        const val MOBILE_REDIRECT_URI = "com.vangeaux.lagrange://oauth"
        const val SESSION_COOKIE_NAME = "connect.sid"
        const val AUTH_METHOD_COOKIE = "auth_method"
        const val MOBILE_AUTH_METHOD = "openid-mobile"
        const val VERIFIER_BYTES = 32
        const val STATE_BYTES = 32
    }
}

internal fun audiobookshelfAuthMethods(payload: String): Set<String> = runCatching {
    val methods = JSONObject(payload).optJSONArray("authMethods") ?: return emptySet()
    buildSet {
        for (index in 0 until methods.length()) {
            methods.optString(index).trim().takeIf(String::isNotBlank)?.let(::add)
        }
    }
}.getOrDefault(emptySet())
