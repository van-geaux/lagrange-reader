package com.vangeaux.lagrange.provider.audiobookshelf

import android.annotation.SuppressLint
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.vangeaux.lagrange.AuthenticationRequiredException
import com.vangeaux.lagrange.ServerCheckResult
import com.vangeaux.lagrange.UserFacingException
import com.vangeaux.lagrange.normalizeServerUrl
import com.vangeaux.lagrange.sameHttpOrigin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal interface AudiobookshelfTokenStore {
    fun read(profileId: String): AudiobookshelfTokens?
    fun write(profileId: String, tokens: AudiobookshelfTokens): Boolean
    fun clear(profileId: String)
}

internal class AudiobookshelfAuthClient(
    private val client: OkHttpClient,
    private val tokenStore: AudiobookshelfTokenStore,
    private val profileId: () -> String?,
    private val nowMillis: () -> Long = System::currentTimeMillis
) {
    private val mutex = Mutex()
    private var loadedProfile: String? = null
    private var current: AudiobookshelfTokens? = null

    suspend fun login(serverUrl: String, username: String, password: String) = withContext(Dispatchers.IO) {
        val base = normalizeServerUrl(serverUrl) ?: throw UserFacingException("Enter a valid Audiobookshelf server URL.")
        if (username.isBlank()) throw UserFacingException("Enter your Audiobookshelf username.")
        if (password.isBlank()) throw UserFacingException("Enter your Audiobookshelf password.")
        val loginProfile = profileId()
        val response = execute(
            Request.Builder().url(audiobookshelfLoginUrl(base))
                .header("Accept", "application/json")
                .header("X-Return-Tokens", "true")
                .post(audiobookshelfLoginPayload(username, password).toRequestBody(JSON))
                .build()
        )
        if (response.first == 401 || response.first == 403) throw UserFacingException("Audiobookshelf rejected this username or password.")
        if (response.first !in 200..299) throw UserFacingException("Audiobookshelf sign-in failed (HTTP ${response.first}).")
        val tokens = audiobookshelfTokens(response.second)
            ?: throw UserFacingException("Audiobookshelf returned an invalid token response.")
        mutex.withLock {
            if (profileId() != loginProfile) throw AuthenticationRequiredException()
            store(tokens, loginProfile)
        }
    }

    suspend fun install(tokens: AudiobookshelfTokens, expectedProfileId: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (profileId() != expectedProfileId) throw AuthenticationRequiredException()
            store(tokens, expectedProfileId)
        }
    }

    suspend fun requestHeaders(
        url: String,
        serverUrl: String,
        expectedProfileId: String? = profileId()
    ): Map<String, String> = withContext(Dispatchers.IO) {
        if (!sameHttpOrigin(url, serverUrl)) return@withContext emptyMap()
        val id = expectedProfileId ?: throw AuthenticationRequiredException()
        val tokens = mutex.withLock {
            if (profileId() != id) throw AuthenticationRequiredException()
            currentTokens(id)
        } ?: throw AuthenticationRequiredException()
        val usable = if (isExpired(tokens)) refresh(serverUrl, tokens, id) ?: throw AuthenticationRequiredException() else tokens
        if (profileId() != id) throw AuthenticationRequiredException()
        mapOf("Authorization" to "Bearer ${usable.accessToken}")
    }

    suspend fun recover(serverUrl: String): Boolean = withContext(Dispatchers.IO) {
        val id = profileId() ?: return@withContext false
        val prior = mutex.withLock { currentTokens(id) } ?: return@withContext false
        refresh(serverUrl, prior, id) != null
    }

    suspend fun clear(profileIdToClear: String? = profileId()) = withContext(Dispatchers.IO) {
        mutex.withLock {
            profileIdToClear?.let(tokenStore::clear)
            if (profileIdToClear == null || loadedProfile == profileIdToClear) {
                current = null
                loadedProfile = profileIdToClear
            }
        }
    }

    suspend fun restore(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val id = profileId() ?: return@withContext false
            current = tokenStore.read(id)
            loadedProfile = id
            current != null
        }
    }

    private suspend fun refresh(
        serverUrl: String,
        prior: AudiobookshelfTokens,
        expectedProfileId: String?
    ): AudiobookshelfTokens? = mutex.withLock {
        val id = expectedProfileId ?: return@withLock null
        if (profileId() != id) return@withLock null
        val latest = currentTokens(id) ?: return@withLock null
        if (latest != prior) return@withLock latest.takeIf { profileId() == id }
        val request = Request.Builder().url(audiobookshelfRefreshUrl(serverUrl))
            .header("Accept", "application/json")
            .header("X-Refresh-Token", prior.refreshToken)
            .post(ByteArray(0).toRequestBody(null))
            .build()
        val result = runCatching { execute(request) }.getOrNull() ?: return@withLock null
        if (profileId() != id || result.first !in 200..299) {
            if (result.first == 401 || result.first == 403) {
                tokenStore.clear(id)
                if (loadedProfile == id) {
                    current = null
                    loadedProfile = id
                }
            }
            return@withLock null
        }
        val rotated = audiobookshelfTokens(result.second) ?: return@withLock null
        store(rotated, id)
        rotated
    }

    private fun isExpired(tokens: AudiobookshelfTokens): Boolean {
        val expiryMillis = audiobookshelfExpiryMillis(tokens.accessToken)
        return expiryMillis != null && expiryMillis <= nowMillis() + REFRESH_SKEW_MS
    }

    private fun currentTokens(expectedProfileId: String? = profileId()): AudiobookshelfTokens? {
        val id = expectedProfileId ?: return null
        if (profileId() != id) return null
        if (id != loadedProfile) {
            current = tokenStore.read(id)
            loadedProfile = id
        }
        return current
    }

    private fun store(tokens: AudiobookshelfTokens, id: String?) {
        current = tokens
        loadedProfile = id
        if (id == null || !tokenStore.write(id, tokens)) throw UserFacingException("Audiobookshelf session could not be saved securely.")
    }

    private fun execute(request: Request): Pair<Int, String> = client.newCall(request).execute().use {
        it.code to it.body?.string().orEmpty()
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        const val REFRESH_SKEW_MS = 60_000L
    }
}

internal class EncryptedAudiobookshelfTokenStore(context: Context) : AudiobookshelfTokenStore {
    private val preferences = context.applicationContext.getSharedPreferences("audiobookshelf_auth", Context.MODE_PRIVATE)

    override fun read(profileId: String): AudiobookshelfTokens? = runCatching {
        val packed = Base64.decode(preferences.getString(key(profileId), null) ?: return null, Base64.DEFAULT)
        require(packed.size > IV_LENGTH)
        val iv = packed.copyOfRange(0, IV_LENGTH)
        val cipherText = packed.copyOfRange(IV_LENGTH, packed.size)
        val clear = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_LENGTH, iv))
        }.doFinal(cipherText).toString(Charsets.UTF_8)
        audiobookshelfTokens(clear)
    }.getOrNull()

    @SuppressLint("ApplySharedPref", "UseKtx")
    override fun write(profileId: String, tokens: AudiobookshelfTokens): Boolean = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        val packed = cipher.iv + cipher.doFinal(JSONObject().put("user", JSONObject()
            .put("accessToken", tokens.accessToken).put("refreshToken", tokens.refreshToken)).toString().toByteArray())
        preferences.edit().putString(key(profileId), Base64.encodeToString(packed, Base64.NO_WRAP)).commit()
    }.getOrDefault(false)

    @SuppressLint("ApplySharedPref", "UseKtx")
    override fun clear(profileId: String) { preferences.edit().remove(key(profileId)).commit() }

    private fun key(id: String) = "token_${Base64.encodeToString(id.toByteArray(), Base64.NO_WRAP or Base64.URL_SAFE)}"

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!store.containsAlias(KEY_ALIAS)) {
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            }.generateKey()
        }
        return (store.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry).secretKey
    }

    private companion object {
        const val KEY_ALIAS = "lagrange_audiobookshelf_auth"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val TAG_LENGTH = 128
    }
}

internal fun audiobookshelfExpiryMillis(accessToken: String): Long? {
    val payload = accessToken.substringAfter('.', "").substringBefore('.', "")
    return runCatching {
        JSONObject(String(java.util.Base64.getUrlDecoder().decode(payload), Charsets.UTF_8))
            .optLong("exp", 0L).takeIf { it > 0L }?.times(1000L)
    }.getOrNull()
}

internal fun audiobookshelfAuthFailure(status: Int): Boolean = status == 401 || status == 403
