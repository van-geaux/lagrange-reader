package com.vangeaux.lagrange.provider.audiobookshelf

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import com.vangeaux.lagrange.AuthenticatedAccountPrincipal
import com.vangeaux.lagrange.AuthenticatedAccountScopeStore
import com.vangeaux.lagrange.AuthenticationRequiredException
import com.vangeaux.lagrange.PROVIDER_AUDIOBOOKSHELF
import com.vangeaux.lagrange.ServerCheckResult
import com.vangeaux.lagrange.ServerProfileStore
import com.vangeaux.lagrange.SessionState
import com.vangeaux.lagrange.UserFacingException
import com.vangeaux.lagrange.core.AuthenticatedMediaModule
import com.vangeaux.lagrange.core.LoginModule
import com.vangeaux.lagrange.core.ProviderSessionModule
import com.vangeaux.lagrange.core.ServerDetectionModule
import com.vangeaux.lagrange.normalizeServerUrl
import com.vangeaux.lagrange.sameHttpOrigin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

internal class AudiobookshelfAuthModuleImpl(
    context: Context,
    private val client: OkHttpClient = OkHttpClient(),
    tokenStore: AudiobookshelfTokenStore = EncryptedAudiobookshelfTokenStore(context.applicationContext)
) : LoginModule, ProviderSessionModule, AuthenticatedMediaModule, ServerDetectionModule {
    private val appContext = context.applicationContext
    private val profiles = ServerProfileStore(appContext)
    private val accountScopes = AuthenticatedAccountScopeStore(appContext)
    private val auth = AudiobookshelfAuthClient(
        client,
        tokenStore,
        profileId = { profiles.activeId() }
    )

    override suspend fun login(username: String, password: String) {
        val profile = profiles.active()
            ?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF }
            ?: throw UserFacingException("Enter a valid Audiobookshelf server URL.")
        val base = normalizeServerUrl(profile.serverUrl)
            ?: throw UserFacingException("Enter a valid Audiobookshelf server URL.")
        try {
            auth.login(base, username, password)
            val result = authenticatedProbe(base, profile.id)
            if (result.statusCode != 200 || result.principal == null) {
                when (result.statusCode) {
                    401, 403 -> throw UserFacingException("Audiobookshelf could not confirm the signed-in account.")
                    200 -> throw UserFacingException("Audiobookshelf returned no stable account identity.")
                    else -> throw UserFacingException("Audiobookshelf account verification failed (HTTP ${result.statusCode}).")
                }
            }
        } catch (error: Exception) {
            clearSession(profile.id)
            throw error
        }
    }

    internal suspend fun loginWithOidc(tokens: AudiobookshelfTokens, expectedProfileId: String) {
        val profile = profiles.active()
            ?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF && it.id == expectedProfileId }
            ?: throw AuthenticationRequiredException()
        val base = normalizeServerUrl(profile.serverUrl)
            ?: throw UserFacingException("Enter a valid Audiobookshelf server URL.")
        try {
            auth.install(tokens, expectedProfileId)
            val result = authenticatedProbe(base, expectedProfileId)
            if (result.statusCode !in 200..299 || result.principal == null) {
                when (result.statusCode) {
                    401, 403 -> throw UserFacingException("Audiobookshelf could not confirm the SSO account.")
                    200 -> throw UserFacingException("Audiobookshelf returned no stable account identity.")
                    else -> throw UserFacingException("Audiobookshelf account verification failed (HTTP ${result.statusCode}).")
                }
            }
        } catch (error: Exception) {
            clearSession(expectedProfileId)
            throw error
        }
    }

    override suspend fun clearSession() {
        val profileId = profiles.active()
            ?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF }
            ?.id
            ?: return
        clearSession(profileId)
    }

    private suspend fun clearSession(profileId: String) = withContext(NonCancellable) {
        auth.clear(profileId)
        accountScopes.deactivate(profileId)
    }

    override suspend fun getSessionState(): SessionState = withContext(Dispatchers.IO) {
        val profile = profiles.active()
            ?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF }
            ?: return@withContext SessionState.Unavailable
        val base = normalizeServerUrl(profile.serverUrl)
            ?: return@withContext SessionState.Unavailable
        try {
            val result = authenticatedProbe(base, profile.id)
            when {
                result.statusCode in 200..299 && result.principal != null -> SessionState.Authenticated
                result.statusCode in 200..299 -> {
                    clearSession(profile.id)
                    SessionState.Unauthenticated
                }
                result.statusCode == 401 || result.statusCode == 403 -> SessionState.Unauthenticated
                else -> SessionState.Unavailable
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: AuthenticationRequiredException) {
            SessionState.Unauthenticated
        } catch (_: Exception) {
            SessionState.Unavailable
        }
    }

    override suspend fun requestHeaders(url: String): Map<String, String> {
        val base = serverUrl() ?: return emptyMap()
        if (!sameHttpOrigin(url, base)) return emptyMap()
        return auth.requestHeaders(url, base)
    }

    override suspend fun recoverAuthentication(): Boolean {
        val base = serverUrl() ?: return false
        return auth.recover(base)
    }

    override suspend fun saveCurrentProfileSession(): Boolean = auth.restore()

    override suspend fun restoreCurrentProfileSession(): Boolean {
        if (!auth.restore()) return false
        val profileId = profiles.active()
            ?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF }
            ?.id
            ?: return false
        if (accountScopes.read(profileId) != null) return true
        return getSessionState() == SessionState.Authenticated
    }

    override suspend fun canReachServer(serverUrl: String): Boolean = checkServer(serverUrl) == ServerCheckResult.Reachable

    override suspend fun checkServer(serverUrl: String): ServerCheckResult = withContext(Dispatchers.IO) {
        val base = normalizeServerUrl(serverUrl) ?: return@withContext ServerCheckResult.MalformedUrl
        try {
            client.newCall(Request.Builder().url(audiobookshelfStatusUrl(base)).get().build()).execute().use { response ->
                when {
                    response.isSuccessful && audiobookshelfStatusResponseRecognized(response.code, response.body?.string().orEmpty()) -> ServerCheckResult.Reachable
                    response.isRedirect -> ServerCheckResult.Redirected
                    else -> ServerCheckResult.HttpFailure
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: UnknownHostException) {
            ServerCheckResult.UnreachableHost
        } catch (_: SocketTimeoutException) {
            ServerCheckResult.Timeout
        } catch (_: SSLException) {
            ServerCheckResult.TlsFailure
        } catch (_: IOException) {
            ServerCheckResult.NetworkFailure
        }
    }

    private suspend fun authenticatedProbe(
        base: String,
        expectedProfileId: String? = profiles.activeId()
    ): AuthenticatedProbeResult = withContext(Dispatchers.IO) {
        val profile = profiles.active()
            ?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF && it.id == expectedProfileId }
            ?: return@withContext AuthenticatedProbeResult(statusCode = 401)
        val url = audiobookshelfRootEndpoint(base, "/api/me")
        val headers = auth.requestHeaders(url, base, profile.id)
        val request = Request.Builder().url(url).get().apply {
            headers.forEach { (name, value) -> header(name, value) }
        }.build()
        client.newCall(request).execute().use { response ->
            val principal = if (response.isSuccessful) {
                audiobookshelfAuthenticatedPrincipal(response.body)
            } else {
                null
            }
            if (profiles.activeId() != profile.id) throw AuthenticationRequiredException()
            if (principal != null) {
                accountScopes.writeAuthoritative(
                    profileId = profile.id,
                    providerId = PROVIDER_AUDIOBOOKSHELF,
                    principal = principal.canonical,
                    equivalentPrincipals = principal.provenAliases
                )
            }
            AuthenticatedProbeResult(response.code, principal)
        }
    }

    private fun audiobookshelfAuthenticatedPrincipal(body: okhttp3.ResponseBody?): AuthenticatedAccountPrincipal? {
        if (body == null) return null
        return runCatching {
            JsonReader(body.charStream()).use { reader ->
                if (reader.peek() != JsonToken.BEGIN_OBJECT) return@use null
                reader.beginObject()
                var userId: String? = null
                while (reader.hasNext() && userId == null) {
                    if (reader.nextName() == "id") {
                        if (reader.peek() == JsonToken.STRING) userId = reader.nextString()
                        else reader.skipValue()
                    } else {
                        reader.skipValue()
                    }
                }
                userId?.trim()?.takeIf(String::isNotBlank)
                    ?.let { AuthenticatedAccountPrincipal(canonical = "id:$it") }
            }
        }.getOrNull()
    }

    private suspend fun serverUrl(): String? =
        normalizeServerUrl(profiles.active()?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF }?.serverUrl.orEmpty())
}

private data class AuthenticatedProbeResult(
    val statusCode: Int,
    val principal: AuthenticatedAccountPrincipal? = null
)
