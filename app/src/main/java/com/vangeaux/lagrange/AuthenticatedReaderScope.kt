package com.vangeaux.lagrange

import android.content.Context
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

internal fun unambiguousPersistenceKey(vararg fields: String): String = buildString {
    fields.forEach { field ->
        append(field.toByteArray(StandardCharsets.UTF_8).size)
        append(':')
        append(field)
    }
}

data class EpubReaderScope(
    val serverUrl: String,
    val profileId: String,
    val providerId: String,
    val accountScope: String
)

internal fun epubReaderPersistenceScopePrefix(
    profileId: String,
    providerId: String,
    accountScope: String,
    serverUrl: String
): String = "v3|" + unambiguousPersistenceKey(
    profileId,
    providerId,
    accountScope,
    normalizeServerUrl(serverUrl).orEmpty()
)

internal fun epubReaderPersistenceScopePrefix(scope: EpubReaderScope): String =
    epubReaderPersistenceScopePrefix(
        profileId = scope.profileId,
        providerId = scope.providerId,
        accountScope = scope.accountScope,
        serverUrl = scope.serverUrl
    )

internal fun readerPersistenceAccountScope(
    profile: ServerProfile,
    authenticatedScope: String?
): String? = authenticatedScope?.takeIf(String::isNotBlank)
    ?: profile.localPersistenceScopeId?.takeIf(String::isNotBlank)

internal fun resolveEpubReaderScope(context: Context, serverUrl: String? = null): EpubReaderScope? {
    val requestedServer = serverUrl?.takeIf(String::isNotBlank)
    val active = ServerProfileStore(context.applicationContext).active()
    val profile = active
        ?.takeIf { requestedServer == null || persistenceServerUrlsMatch(it.serverUrl, requestedServer) }
        ?: return null
    val accountScope = readerPersistenceAccountScope(
        profile,
        AuthenticatedAccountScopeStore(context.applicationContext).read(profile.id)
    ) ?: return null
    return EpubReaderScope(
        serverUrl = normalizeServerUrl(profile.serverUrl) ?: profile.serverUrl.trim(),
        profileId = profile.id,
        providerId = profile.providerId,
        accountScope = accountScope
    )
}

/** Stable reader appearance owner for the active server/account, or the local owner. */
internal fun resolveReaderPreferenceOwner(
    context: Context,
    serverUrl: String? = null
): ReaderPreferenceOwner? {
    val requestedServer = serverUrl?.takeIf(String::isNotBlank)
    val active = ServerProfileStore(context.applicationContext).active()
    if (active == null) {
        return if (requestedServer == null) LocalReaderPreferenceOwner else null
    }
    if (requestedServer != null && !persistenceServerUrlsMatch(active.serverUrl, requestedServer)) {
        return null
    }
    val accountScope = AuthenticatedAccountScopeStore(context.applicationContext)
        .read(active.id)
        ?.takeIf(String::isNotBlank)
        ?: return null
    return readerPreferenceOwner(active, accountScope)
}

/** Stable reader appearance owner for an explicit configured profile. */
internal fun resolveReaderPreferenceOwnerForProfile(
    context: Context,
    profileId: String?
): ReaderPreferenceOwner? {
    val profileStore = ServerProfileStore(context.applicationContext)
    val id = profileId?.takeIf(String::isNotBlank) ?: profileStore.activeId() ?: return null
    val profile = profileStore.readAll().firstOrNull { it.id == id } ?: return null
    val accountScope = AuthenticatedAccountScopeStore(context.applicationContext)
        .read(profile.id)
        ?.takeIf(String::isNotBlank)
        ?: return null
    return readerPreferenceOwner(profile, accountScope)
}

internal fun epubPublicationFingerprint(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count > 0) digest.update(buffer, 0, count)
        }
    }
    return "sha256:" + digest.digest().joinToString("") { byte -> "%02x".format(byte) }
}

internal fun verifiedEpubPublicationFingerprint(file: File): String? =
    runCatching { epubPublicationFingerprint(file) }.getOrNull()
