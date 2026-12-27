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
    displayName = "Local libraries",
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
        selectedLibraryId = null,
        localPersistenceScopeId = localProfilePersistenceScopeId(profileId),
        librarySourceId = source.id
    )
}

internal fun reconcileLibrarySourceProfiles(
    profiles: List<ServerProfile>,
    sources: List<LibrarySource>,
    validLibraryIds: Set<String> = sources.mapTo(mutableSetOf()) { it.id }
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
            selectedLibraryId = existing.selectedLibraryId,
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
            if (profile.providerId == PROVIDER_LIBRARY_SOURCE &&
                profile.selectedLibraryId != null && profile.selectedLibraryId !in localSourceIds &&
                profile.selectedLibraryId !in validLibraryIds
            ) {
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

internal data class LibrarySource(
    val id: String,
    val name: String,
    val kind: LibrarySourceKind,
    val root: String,
    val rootId: String = id,
    val relativePath: String = "",
    val organization: LibraryOrganization = LibraryOrganization.FOLDER_AS_BOOK
) {
    init {
        require(id.isNotBlank())
        require(name.isNotBlank())
        require(root.isNotBlank())
        require(rootId.isNotBlank())
        require(safeLibraryDefinitionPath(relativePath) == relativePath)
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
                    root = root
                )
            }.getOrNull()
        }
    }
}

internal enum class LibraryOrganization(val storageValue: String) {
    FILE_AS_BOOK("file_as_book"),
    FOLDER_AS_BOOK("folder_as_book");

    companion object {
        fun fromStorage(value: String?): LibraryOrganization =
            entries.firstOrNull { it.storageValue == value } ?: FOLDER_AS_BOOK
    }
}

internal fun safeLibraryDefinitionPath(value: String): String {
    val trimmed = value.trim()
    require(!trimmed.startsWith('/')) { "Library path must be relative to its registered root." }
    val normalized = trimmed.trimEnd('/')
    if (normalized.isEmpty()) return ""
    val segments = normalized.split('/')
    require(segments.all { it.isNotBlank() && it != "." && it != ".." }) {
        "Library path must stay inside its registered root."
    }
    return segments.joinToString("/")
}

internal data class LibraryDefinition(
    val id: String,
    val rootId: String,
    val name: String,
    val relativePath: String,
    val organization: LibraryOrganization
) {
    init {
        require(id.isNotBlank())
        require(rootId.isNotBlank())
        require(name.isNotBlank())
        require(safeLibraryDefinitionPath(relativePath) == relativePath)
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("rootId", rootId)
        .put("name", name)
        .put("relativePath", relativePath)
        .put("organization", organization.storageValue)

    companion object {
        fun fromJson(json: JSONObject): LibraryDefinition? {
            val id = json.optString("id").trim().takeIf(String::isNotEmpty) ?: return null
            val rootId = json.optString("rootId").trim().takeIf(String::isNotEmpty) ?: return null
            val name = json.optString("name").trim().takeIf(String::isNotEmpty) ?: return null
            val path = runCatching { safeLibraryDefinitionPath(json.optString("relativePath")) }.getOrNull() ?: return null
            return LibraryDefinition(
                id = id,
                rootId = rootId,
                name = name,
                relativePath = path,
                organization = LibraryOrganization.fromStorage(json.optString("organization"))
            )
        }
    }
}

internal fun librarySourceView(root: LibrarySource, library: LibraryDefinition): LibrarySource {
    require(root.id == library.rootId)
    return root.copy(
        id = library.id,
        name = library.name,
        rootId = root.id,
        relativePath = library.relativePath,
        organization = library.organization
    )
}

internal fun libraryDefinitionPath(useEntireRoot: Boolean, selectedFolder: String): String =
    if (useEntireRoot) "" else safeLibraryDefinitionPath(selectedFolder)

internal fun migrateLegacyLibraries(sources: List<LibrarySource>): List<LibraryDefinition> =
    sources.map { source ->
        LibraryDefinition(
            id = source.id,
            rootId = source.id,
            name = source.name,
            relativePath = "",
            organization = LibraryOrganization.FOLDER_AS_BOOK
        )
    }

internal class LibraryDefinitionStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun readAll(roots: List<LibrarySource>): List<LibraryDefinition> {
        val raw = preferences.getString(LIBRARIES_KEY, null)
        if (raw != null) return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    array.optJSONObject(index)?.let(LibraryDefinition::fromJson)?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
        val migrated = migrateLegacyLibraries(roots)
        save(migrated)
        return migrated
    }

    @Synchronized
    fun upsert(library: LibraryDefinition, roots: List<LibrarySource>) {
        val items = readAll(roots).associateBy { it.id }.toMutableMap()
        items[library.id] = library
        save(items.values.toList())
    }

    @Synchronized
    fun remove(libraryId: String, roots: List<LibrarySource>) {
        save(readAll(roots).filterNot { it.id == libraryId })
    }

    @Synchronized
    fun removeRoot(rootId: String, roots: List<LibrarySource>) {
        save(readAll(roots).filterNot { it.rootId == rootId })
    }

    private fun save(libraries: List<LibraryDefinition>) {
        preferences.edit().putString(LIBRARIES_KEY, JSONArray(libraries.map(LibraryDefinition::toJson)).toString()).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "library_definitions"
        const val LIBRARIES_KEY = "libraries"
    }
}

internal fun newLibraryDefinitionId(): String = "library-${UUID.randomUUID()}"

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

    private fun save(sources: List<LibrarySource>) {
        preferences.edit().putString(SOURCES_KEY, JSONArray(sources.map(LibrarySource::toJson)).toString()).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "library_sources"
        const val SOURCES_KEY = "sources"
    }
}

internal fun newLibrarySourceId(): String = "source-${UUID.randomUUID()}"
