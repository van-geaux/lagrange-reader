package com.vangeaux.lagrange.provider

import com.vangeaux.lagrange.*

import android.content.Context
import com.vangeaux.lagrange.PROVIDER_KAVITA
import com.vangeaux.lagrange.provider.komga.KomgaRepository
import com.vangeaux.lagrange.provider.kavita.KavitaRepository
import com.vangeaux.lagrange.provider.grimmory.GrimmoryRepository
import com.vangeaux.lagrange.provider.opds.OpdsRepository
import com.vangeaux.lagrange.provider.audiobookshelf.AudiobookshelfRepository
import com.vangeaux.lagrange.provider.librarysource.LibrarySourceRepository
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_LIBRARY_SOURCE
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_WEBDAV
import com.vangeaux.lagrange.provider.librarysource.librarySourceRepositoryForProfile

class ProviderRepositoryResolver(private val context: Context) {
    suspend fun resolve(
        _serverUrl: String,
        providerId: String,
        fallback: BookOrbitDataSource
    ): BookOrbitDataSource {
        return when (providerId) {
            PROVIDER_KOMGA -> KomgaRepository(context)
            PROVIDER_KAVITA -> KavitaRepository(context)
            PROVIDER_GRIMMORY -> GrimmoryRepository(context)
            PROVIDER_AUDIOBOOKSHELF -> AudiobookshelfRepository(context)
            PROVIDER_LIBRARY_SOURCE, PROVIDER_WEBDAV -> {
                val profiles = ServerProfileStore(context)
                val matches = { profile: ServerProfile ->
                    profile.providerId == providerId && persistenceServerUrlsMatch(profile.serverUrl, _serverUrl)
                }
                val profile = profiles.active()?.takeIf(matches) ?: profiles.readAll().firstOrNull(matches)
                profile?.let { librarySourceRepositoryForProfile(context, it) }
                    ?: LibrarySourceRepository(context)
            }
            PROVIDER_OPDS -> OpdsRepository(context, _serverUrl)
            PROVIDER_CALIBRE_WEB_AUTOMATED -> {
                val profiles = ServerProfileStore(context)
                val legacyProfile = profiles.active()
                    ?.takeIf { it.providerId == PROVIDER_CALIBRE_WEB_AUTOMATED && serverUrlsMatch(it.serverUrl, _serverUrl) }
                    ?: profiles.readAll().firstOrNull {
                        it.providerId == PROVIDER_CALIBRE_WEB_AUTOMATED && serverUrlsMatch(it.serverUrl, _serverUrl)
                    }
                OpdsRepository(context, _serverUrl, legacyCwaProfileId = legacyProfile?.id, legacyCwa = true)
            }
            PROVIDER_BOOKORBIT -> BookOrbitRepository(context)
            else -> fallback
        }
    }
}
