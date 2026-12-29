package com.vangeaux.lagrange

import android.content.Context
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_LIBRARY_SOURCE
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_WEBDAV
import com.vangeaux.lagrange.provider.librarysource.LibrarySource
import com.vangeaux.lagrange.provider.librarysource.LibrarySourceKind
import com.vangeaux.lagrange.provider.librarysource.LibraryDefinitionStore
import com.vangeaux.lagrange.provider.librarysource.reconcileLibrarySourceProfiles
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A configured BookOrbit server. Credentials remain in the server session, not here. */
data class ServerProfile(
    val id: String,
    val serverUrl: String,
    val providerId: String = "bookorbit",
    val displayName: String = serverUrl,
    val selectedLibraryId: String? = null,
    val lastUsedAtMillis: Long = 0L,
    /** Stable local persistence identity for profiles that do not authenticate remotely. */
    val localPersistenceScopeId: String? = null,
    val librarySourceId: String? = null
)

const val PROVIDER_BOOKORBIT = "bookorbit"
const val PROVIDER_KOMGA = "komga"
const val PROVIDER_KAVITA = "kavita"
const val PROVIDER_GRIMMORY = "grimmory"
const val PROVIDER_AUDIOBOOKSHELF = "audiobookshelf"
const val PROVIDER_OPDS = "opds"
const val PROVIDER_CALIBRE_WEB_AUTOMATED = "calibre-web-automated"

internal fun localProfilePersistenceScopeId(profileId: String): String? =
    profileId.takeIf(String::isNotBlank)?.let { "local-profile:$it" }

internal fun persistenceServerUrlsMatch(current: String, candidate: String): Boolean {
    if (serverUrlsMatch(current, candidate)) return true
    val left = runCatching { java.net.URI(current.trim()) }.getOrNull() ?: return false
    val right = runCatching { java.net.URI(candidate.trim()) }.getOrNull() ?: return false
    if (
        left.scheme.isNullOrBlank() || left.isOpaque || right.isOpaque ||
        left.scheme.equals("http", true) || left.scheme.equals("https", true) ||
        !left.scheme.equals(right.scheme, true) || left.rawAuthority.isNullOrBlank() ||
        right.rawAuthority.isNullOrBlank() || left.userInfo != null || right.userInfo != null ||
        left.query != null || right.query != null || left.fragment != null || right.fragment != null
    ) return false
    return left.rawAuthority.equals(right.rawAuthority, true) &&
        left.rawPath.orEmpty().trimEnd('/') == right.rawPath.orEmpty().trimEnd('/')
}

fun serverProviderBadgeLabel(providerId: String): String =
    if (providerId == PROVIDER_LIBRARY_SOURCE) "local" else providerId

fun serverProviderDisplayName(providerId: String): String = when (providerId) {
    PROVIDER_KOMGA -> "Komga"
    PROVIDER_KAVITA -> "Kavita"
    PROVIDER_BOOKORBIT -> "BookOrbit"
    PROVIDER_GRIMMORY -> "Grimmory"
    PROVIDER_AUDIOBOOKSHELF -> "Audiobookshelf"
    PROVIDER_OPDS -> "OPDS"
    PROVIDER_CALIBRE_WEB_AUTOMATED -> "Calibre-Web Automated"
    PROVIDER_WEBDAV -> "WebDAV"
    PROVIDER_LIBRARY_SOURCE -> "Local libraries"
    else -> "server"
}

fun providerServerLabel(providerId: String): String = "${serverProviderDisplayName(providerId)} server"

internal fun canRemoveConfiguredLibraryProfile(profile: ServerProfile, isCurrent: Boolean): Boolean =
    !isCurrent && (profile.providerId == PROVIDER_LIBRARY_SOURCE || profile.providerId == PROVIDER_WEBDAV)

internal fun canRemoveLibraryDefinition(profile: ServerProfile?): Boolean =
    profile?.providerId == PROVIDER_LIBRARY_SOURCE || profile?.providerId == PROVIDER_WEBDAV

class ServerProfileStore(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun readAll(): List<ServerProfile> = runCatching {
        val array = JSONArray(preferences.getString(PROFILES_KEY, "[]"))
        buildList {
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.toProfile()?.let(::add)
            }
        }.sortedByDescending { it.lastUsedAtMillis }
    }.getOrDefault(emptyList())

    @Synchronized
    fun activeId(): String? = preferences.getString(ACTIVE_ID_KEY, null)

    @Synchronized
    fun active(): ServerProfile? = readAll().firstOrNull { it.id == activeId() }

    @Synchronized
    fun upsert(profile: ServerProfile, makeActive: Boolean = true) {
        val current = readAll().associateBy { it.id }.toMutableMap()
        current[profile.id] = profile
        val editor = preferences.edit().putString(
            PROFILES_KEY,
            JSONArray(current.values.map { it.toJson() }).toString()
        )
        if (makeActive) editor.putString(ACTIVE_ID_KEY, profile.id)
        editor.apply()
    }

    @Synchronized
    fun markActive(profileId: String): ServerProfile? {
        val profile = readAll().firstOrNull { it.id == profileId } ?: return null
        upsert(profile.copy(lastUsedAtMillis = System.currentTimeMillis()), makeActive = true)
        return profile
    }

    @Synchronized
    fun updateSelectedLibrary(profileId: String, libraryId: String?) {
        readAll().firstOrNull { it.id == profileId }?.let {
            upsert(it.copy(selectedLibraryId = libraryId), makeActive = activeId() == profileId)
        }
    }

    @Synchronized
    internal fun reconcileLibrarySources(sources: List<LibrarySource>) {
        val localRootIds = sources.asSequence()
            .filter { it.kind == com.vangeaux.lagrange.provider.librarysource.LibrarySourceKind.LOCAL_FOLDER }
            .mapTo(mutableSetOf()) { it.id }
        val validLibraryIds = LibraryDefinitionStore(appContext).readAll(sources)
            .filter { it.rootId in localRootIds }
            .mapTo(mutableSetOf()) { it.id }
        val reconciled = reconcileLibrarySourceProfiles(readAll(), sources, validLibraryIds)
        val active = activeId()
        val editor = preferences.edit()
            .putString(PROFILES_KEY, JSONArray(reconciled.map { it.toJson() }).toString())
        if (reconciled.none { it.id == active }) {
            editor.putString(ACTIVE_ID_KEY, reconciled.firstOrNull()?.id)
        }
        editor.apply()
    }

    @Synchronized
    fun remove(profileId: String) {
        val remaining = readAll().filterNot { it.id == profileId }
        preferences.edit()
            .putString(PROFILES_KEY, JSONArray(remaining.map { it.toJson() }).toString())
            .apply()
        if (activeId() == profileId) {
            preferences.edit().putString(ACTIVE_ID_KEY, remaining.firstOrNull()?.id).apply()
        }
    }

    private fun JSONObject.toProfile(): ServerProfile? {
        val id = optString("id").trim().takeIf { it.isNotBlank() } ?: return null
        val url = optString("serverUrl").trim().takeIf { it.isNotBlank() } ?: return null
        val providerId = optString("providerId", "bookorbit")
        return ServerProfile(
            id = id,
            serverUrl = url,
            providerId = providerId,
            displayName = optString("displayName", url).ifBlank { url },
            selectedLibraryId = optString("selectedLibraryId").takeIf { it.isNotBlank() },
            lastUsedAtMillis = optLong("lastUsedAtMillis", 0L),
            localPersistenceScopeId = optString("localPersistenceScopeId")
                .takeIf(String::isNotBlank)
                ?: localProfilePersistenceScopeId(id).takeIf {
                    providerId == PROVIDER_LIBRARY_SOURCE || providerId == PROVIDER_WEBDAV
                },
            librarySourceId = optString("librarySourceId").takeIf(String::isNotBlank)
        )
    }

    private fun ServerProfile.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("serverUrl", serverUrl)
        .put("providerId", providerId)
        .put("displayName", displayName)
        .put("selectedLibraryId", selectedLibraryId)
        .put("lastUsedAtMillis", lastUsedAtMillis)
        .put("localPersistenceScopeId", localPersistenceScopeId)
        .put("librarySourceId", librarySourceId)

    private companion object {
        const val PREFERENCES_NAME = "server_profiles"
        const val PROFILES_KEY = "profiles"
        const val ACTIVE_ID_KEY = "active_profile_id"
    }
}

internal fun serverProfileId(serverUrl: String): String =
    normalizeServerUrl(serverUrl)?.lowercase() ?: serverUrl.trim().lowercase()

internal fun newServerProfileId(): String = "profile-${UUID.randomUUID()}"
