package com.vangeaux.lagrange.provider.librarysource

import android.content.Context
import com.vangeaux.lagrange.ServerProfile
import com.vangeaux.lagrange.localProfilePersistenceScopeId
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID

const val PROVIDER_LIBRARY_SOURCE = "library-source"
const val PROVIDER_WEBDAV = "webdav"
internal const val LIBRARY_SOURCE_PROFILE_ID = "library-source-profile"
internal const val LIBRARY_SOURCE_SERVER_URL = "library-source://local"

internal fun librarySourceDownloadStorageScopeId(sourceId: String): String? {
    if (sourceId.isBlank()) return null
    val identity = "$LIBRARY_SOURCE_PROFILE_ID\u0000$sourceId"
    val digest = java.security.MessageDigest.getInstance("SHA-256")
        .digest(identity.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
        .take(32)
    return "library-source:$digest"
}

internal fun librarySourceServerProfile(): ServerProfile = ServerProfile(
    id = LIBRARY_SOURCE_PROFILE_ID,
    serverUrl = LIBRARY_SOURCE_SERVER_URL,
    providerId = PROVIDER_LIBRARY_SOURCE,
    displayName = "Folder libraries",
    localPersistenceScopeId = localProfilePersistenceScopeId(LIBRARY_SOURCE_PROFILE_ID)
)

internal fun librarySourceWebDavServerProfile(source: LibrarySource): ServerProfile {
    require(source.kind == LibrarySourceKind.WEBDAV)
    val profileId = "webdav-source-${source.id}"
    return ServerProfile(
        id = profileId,
        serverUrl = source.root,
        providerId = PROVIDER_WEBDAV,
        displayName = source.name,
        selectedLibraryId = source.id,
        localPersistenceScopeId = localProfilePersistenceScopeId(profileId),
        librarySourceId = source.id
    )
}

internal fun reconcileLibrarySourceProfiles(
    profiles: List<ServerProfile>,
    sources: List<LibrarySource>
): List<ServerProfile> {
    val webDavSources = sources.filter { it.kind == LibrarySourceKind.WEBDAV }
    val existingBySource = profiles.asSequence()
        .filter { it.providerId == PROVIDER_WEBDAV }
        .associateBy { profile ->
            profile.librarySourceId
                ?: profile.id.removePrefix("webdav-source-").takeIf { it != profile.id }
        }
    val reconciled = webDavSources.map { source ->
        val target = librarySourceWebDavServerProfile(source)
        val existing = existingBySource[source.id]
            ?: profiles.firstOrNull { it.id == target.id }
        existing?.copy(
            serverUrl = target.serverUrl,
            providerId = PROVIDER_WEBDAV,
            displayName = target.displayName,
            selectedLibraryId = source.id,
            localPersistenceScopeId = existing.localPersistenceScopeId
                ?: target.localPersistenceScopeId,
            librarySourceId = source.id
        ) ?: target
    }
    val localSourceIds = sources.asSequence()
        .filter { it.kind == LibrarySourceKind.LOCAL_FOLDER }
        .mapTo(mutableSetOf()) { it.id }
    val retainedProfiles = profiles.filterNot { it.providerId == PROVIDER_WEBDAV }
        .map { profile ->
            if (profile.providerId == PROVIDER_LIBRARY_SOURCE && profile.selectedLibraryId !in localSourceIds) {
                profile.copy(selectedLibraryId = null)
            } else {
                profile
            }
        }
    return (retainedProfiles + reconciled).distinctBy(ServerProfile::id)
}

private fun isValidLibrarySourceWebDavRoot(value: String): Boolean = runCatching {
    val uri = URI(value)
    val pathSegments = uri.path.orEmpty().split('/')
    (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
        !uri.host.isNullOrBlank() && uri.userInfo == null && uri.query == null && uri.fragment == null &&
        pathSegments.none { it == "." || it == ".." }
}.getOrDefault(false)

internal fun isSecureWebDavRoot(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() &&
        uri.userInfo == null && uri.query == null && uri.fragment == null
}.getOrDefault(false)

internal fun requiresHttpsForWebDavCredentials(root: String, username: String, password: String): Boolean =
    username.isNotBlank() && password.isNotBlank() && !isSecureWebDavRoot(root)

internal enum class LibrarySourceKind(val storageValue: String) {
    LOCAL_FOLDER("local_folder"),
    WEBDAV("webdav");

    companion object {
        fun fromStorage(value: String?): LibrarySourceKind? = entries.firstOrNull { it.storageValue == value }
    }
}

internal enum class FolderOrganization(val storageValue: String) {
    SERIES_AS_FOLDERS("series_as_folders"),
    BOOK_AS_FOLDER("book_as_folder");

    companion object {
        fun fromStorage(value: String?): FolderOrganization =
            entries.firstOrNull { it.storageValue == value } ?: BOOK_AS_FOLDER
    }
}

internal data class LibrarySource(
    val id: String,
    val name: String,
    val kind: LibrarySourceKind,
    val root: String,
    val organization: FolderOrganization
) {
    init {
        require(id.isNotBlank())
        require(name.isNotBlank())
        require(root.isNotBlank())
        when (kind) {
            LibrarySourceKind.LOCAL_FOLDER -> require(root.startsWith("content://"))
            LibrarySourceKind.WEBDAV -> require(isValidLibrarySourceWebDavRoot(root))
        }
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("kind", kind.storageValue)
        .put("root", root)
        .put("organization", organization.storageValue)

    companion object {
        fun fromJson(json: JSONObject): LibrarySource? {
            val id = json.optString("id").trim().takeIf(String::isNotEmpty) ?: return null
            val name = json.optString("name").trim().takeIf(String::isNotEmpty) ?: return null
            val kind = LibrarySourceKind.fromStorage(json.optString("kind")) ?: return null
            val root = json.optString("root").trim().takeIf(String::isNotEmpty) ?: return null
            return runCatching {
                LibrarySource(
                    id = id,
                    name = name,
                    kind = kind,
                    root = root,
                    organization = FolderOrganization.fromStorage(json.optString("organization"))
                )
            }.getOrNull()
        }
    }
}

internal class LibrarySourceStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun readAll(): List<LibrarySource> = runCatching {
        val array = JSONArray(preferences.getString(SOURCES_KEY, "[]"))
        buildList {
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.let(LibrarySource::fromJson)?.let(::add)
            }
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun upsert(source: LibrarySource) {
        val sources = readAll().associateBy { it.id }.toMutableMap()
        sources[source.id] = source
        save(sources.values.toList())
    }

    @Synchronized
    fun remove(sourceId: String) {
        save(readAll().filterNot { it.id == sourceId })
    }

    @Synchronized
    fun updateOrganization(sourceId: String, organization: FolderOrganization): Boolean {
        val current = readAll().firstOrNull { it.id == sourceId } ?: return false
        upsert(current.copy(organization = organization))
        return true
    }

    private fun save(sources: List<LibrarySource>) {
        preferences.edit().putString(SOURCES_KEY, JSONArray(sources.map(LibrarySource::toJson)).toString()).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "library_sources"
        const val SOURCES_KEY = "sources"
    }
}

internal fun newLibrarySourceId(): String = "source-${UUID.randomUUID()}"
