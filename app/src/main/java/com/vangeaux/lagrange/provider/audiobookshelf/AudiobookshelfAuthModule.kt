package com.vangeaux.lagrange.provider.audiobookshelf

import android.content.Context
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
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

internal class AudiobookshelfAuthModuleImpl(
    context: Context,
    private val client: OkHttpClient = OkHttpClient()
) : LoginModule, ProviderSessionModule, AuthenticatedMediaModule, ServerDetectionModule {
    private val appContext = context.applicationContext
    private val profiles = ServerProfileStore(appContext)
    private val auth = AudiobookshelfAuthClient(
        client,
        EncryptedAudiobookshelfTokenStore(appContext),
        profileId = { profiles.activeId() }
    )

    override suspend fun login(username: String, password: String) {
        val base = serverUrl() ?: throw UserFacingException("Enter a valid Audiobookshelf server URL.")
        auth.login(base, username, password)
        val result = authenticatedProbe(base)
        if (result != 200) {
            auth.clear()
            if (result == 401 || result == 403) throw UserFacingException("Audiobookshelf could not confirm the signed-in account.")
            throw UserFacingException("Audiobookshelf account verification failed (HTTP $result).")
        }
    }

    override suspend fun clearSession() = auth.clear()

    override suspend fun getSessionState(): SessionState = withContext(Dispatchers.IO) {
        val base = serverUrl() ?: return@withContext SessionState.Unavailable
        try {
            when (authenticatedProbe(base)) {
                in 200..299 -> SessionState.Authenticated
                401, 403 -> SessionState.Unauthenticated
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

    override suspend fun restoreCurrentProfileSession(): Boolean = auth.restore()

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

    private suspend fun authenticatedProbe(base: String): Int = withContext(Dispatchers.IO) {
        val url = audiobookshelfRootEndpoint(base, "/api/me")
        val headers = auth.requestHeaders(url, base)
        val request = Request.Builder().url(url).get().apply {
            headers.forEach { (name, value) -> header(name, value) }
        }.build()
        client.newCall(request).execute().use { it.code }
    }

    private suspend fun serverUrl(): String? =
        normalizeServerUrl(profiles.active()?.takeIf { it.providerId == PROVIDER_AUDIOBOOKSHELF }?.serverUrl.orEmpty())
}
