package com.vangeaux.lagrange

import android.content.Context
import com.vangeaux.lagrange.provider.komga.KomgaRepository
import com.vangeaux.lagrange.provider.kavita.KavitaRepository
import com.vangeaux.lagrange.provider.grimmory.GrimmoryRepository
import com.vangeaux.lagrange.provider.opds.OpdsRepository
import com.vangeaux.lagrange.provider.audiobookshelf.AudiobookshelfRepository
import com.vangeaux.lagrange.core.DownloadModule
import com.vangeaux.lagrange.provider.bookorbit.BookOrbitModuleSet

import com.vangeaux.lagrange.provider.*
import com.vangeaux.lagrange.epubtts.EpubTtsModuleImpl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AppGraph private constructor(
    private val dependencies: Dependencies
) {
    private val repository = dependencies.repository
    private val sessionHistoryStore = dependencies.sessionHistoryStore
    val coordinator = dependencies.coordinator

    constructor(context: Context) : this(
        createDependencies(
            context.applicationContext,
            // The Application context is created once, so re-wrap it with the currently selected
            // app locale for coordinator messages shown after an in-app language change.
            AppLocale.wrap(context.applicationContext)
        )
    )

    internal constructor(coordinator: AppCoordinator) : this(
        Dependencies(repository = null, sessionHistoryStore = null, coordinator = coordinator)
    )

    fun configureAudioPlayback(controller: ReadiumAudioPlaybackController) {
        val sessionHistoryStore = sessionHistoryStore ?: return
        val reconfigure: (BookOrbitDataSource) -> Unit = { source ->
            val bookOrbitRepository = source as? BookOrbitRepository
            coordinator.setAudioPlaybackOpener(
                audioPlaybackOpenerForRepositoryType(source.javaClass) { state, playWhenReady ->
                    controller.restorePersistedSession(state, playWhenReady)
                }
            )
            if (bookOrbitRepository == null) {
                coordinator.setAudioSessionHistoryOpener(null)
                if (source is GrimmoryRepository || source is AudiobookshelfRepository ||
                    source is com.vangeaux.lagrange.provider.librarysource.LibrarySourceRepository
                ) {
                    val authenticatedMedia = resolveProviderAuthenticatedMediaModule(source)
                    controller.setStreamingAuthentication(
                        headersProvider = { url -> authenticatedMedia.requestHeaders(url.toString()) },
                        recoverAuthentication = authenticatedMedia::recoverAuthentication
                    )
                    if (source is GrimmoryRepository) {
                        controller.setSessionHistoryStore(
                            store = sessionHistoryStore,
                            serverUrlProvider = source::getServerUrl
                        )
                    }
                }
            } else {
                controller.setStreamingAuthentication(
                    headersProvider = { url ->
                        bookOrbitRepository.streamingRequestHeaders(url.toString())
                    },
                    recoverAuthentication = bookOrbitRepository::recoverStreamingAuthentication
                )
                controller.setSessionHistoryStore(
                    store = sessionHistoryStore,
                    serverUrlProvider = bookOrbitRepository::getServerUrl
                )
                coordinator.setAudioPlaybackOpener { state, playWhenReady ->
                    controller.restorePersistedSession(state, playWhenReady)
                }
                coordinator.setAudioSessionHistoryOpener(controller::openFromSessionHistory)
            }
        }
        coordinator.setAudioPlaybackReconfigurer(reconfigure)
        repository?.let(reconfigure)
        coordinator.setAudioPlaybackCloser {
            controller.discardPendingOutboundSession()
            controller.close()
        }
    }

    private data class Dependencies(
        val repository: BookOrbitDataSource?,
        val sessionHistoryStore: AudiobookSessionHistoryStore?,
        val coordinator: AppCoordinator
    )

    companion object {
        private fun createDependencies(context: Context, uiContext: Context): Dependencies {
            val serverProfileStore = ServerProfileStore(context)
            val activeProfile = serverProfileStore.active()
            val repository: BookOrbitDataSource = when (activeProfile?.providerId) {
                PROVIDER_KOMGA -> KomgaRepository(context)
                PROVIDER_KAVITA -> KavitaRepository(context)
                PROVIDER_GRIMMORY -> GrimmoryRepository(context)
                PROVIDER_AUDIOBOOKSHELF -> AudiobookshelfRepository(context)
                com.vangeaux.lagrange.provider.librarysource.PROVIDER_LIBRARY_SOURCE,
                com.vangeaux.lagrange.provider.librarysource.PROVIDER_WEBDAV ->
                    com.vangeaux.lagrange.provider.librarysource.librarySourceRepositoryForProfile(context, activeProfile)
                        ?: com.vangeaux.lagrange.provider.librarysource.LibrarySourceRepository(context)
                PROVIDER_OPDS -> OpdsRepository(context, activeProfile.serverUrl)
                PROVIDER_CALIBRE_WEB_AUTOMATED -> OpdsRepository(
                    context, activeProfile.serverUrl, legacyCwaProfileId = activeProfile.id
                )
                else -> BookOrbitRepository(context)
            }
            val sessionHistoryStore = AudiobookSessionHistoryStore(context)
            val localReadingSessionHistoryStore = LocalReadingSessionHistoryStore(context)
            val preferencesStore = AppPreferencesStore(context)
            val repositoryResolver = ProviderRepositoryResolver(context)
            val coordinator = AppCoordinator(
                repository,
                releaseChecker = GitHubReleaseChecker()::check,
                readIgnoredReleaseTag = preferencesStore::readIgnoredReleaseTag,
                saveIgnoredReleaseTag = preferencesStore::saveIgnoredReleaseTag,
                schedulerOverride = WorkManagerDownloadScheduler(context),
                serverProfileStore = serverProfileStore,
                repositoryResolver = repositoryResolver::resolve,
                readerLifecycleModule = ReaderLifecycleModuleImpl(context),
                downloadModuleResolver = ::resolveProviderDownloadModule,
                localBooksModuleResolver = ::resolveProviderLocalBooksModule,
                readingStatusModuleResolver = ::resolveProviderReadingStatusModule,
                readingProgressModuleResolver = ::resolveProviderReadingProgressModule,
                readingSessionModuleResolver = ::resolveProviderReadingSessionModule,
                annotationModuleResolver = ::resolveProviderAnnotationModule,
                achievementModuleResolver = ::resolveProviderAchievementModule,
                statisticsModuleResolver = ::resolveProviderStatisticsModule
                , smartScopeModuleResolver = ::resolveProviderSmartScopeModule
                , collectionCatalogModuleResolver = ::resolveProviderCollectionCatalogModule
                , authorModuleResolver = ::resolveProviderAuthorModule
                , bookDetailModuleResolver = ::resolveProviderBookDetailModule
                , bookCoverModuleResolver = ::resolveProviderBookCoverModule
                , bookCatalogModuleResolver = ::resolveProviderBookCatalogModule
                , homeShelfModuleResolver = ::resolveProviderHomeShelfModule
                , libraryModuleResolver = ::resolveProviderLibraryModule
                , loginModuleResolver = ::resolveProviderLoginModule
                , serverDetectionModuleResolver = ::resolveProviderServerDetectionModule
                , readerModuleResolver = ::resolveProviderReaderModule
                , seriesCatalogModuleResolver = ::resolveProviderSeriesCatalogModule
                , serverSelectionModuleResolver = ::resolveProviderServerSelectionModule
                , cacheModuleResolver = ::resolveProviderCacheModule
                , featureAvailabilityResolver = ::resolveProviderFeatureAvailability
                , providerSessionModuleResolver = ::resolveProviderSessionModule
                , bookOrbitOidcModuleResolver = ::resolveProviderServerHostedOidcModule
                , uiContext = uiContext
                , savedLoginCredentialsStore = SavedLoginCredentialsStore(context)
                , serverLossFriendlyModeProvider = preferencesStore::readServerLossFriendlyMode
                , syncedAccountProvider = {
                    // An active binding is written only after an authoritative identity
                    // response. Signing out, starting another sign-in and switching away from
                    // the profile all deactivate it, so it marks a profile whose account was
                    // synced here and has stayed in use since.
                    serverProfileStore.activeId()
                        ?.let { profileId -> AuthenticatedAccountScopeStore(context).read(profileId) }
                        ?.isNotBlank() == true
                }
                , accountScopeProvider = {
                    serverProfileStore.activeId()
                        ?.let { profileId -> AuthenticatedAccountScopeStore(context).read(profileId) }
                }
                , sessionConfirmedListener = { profileId ->
                    // Automatic downloads that paused for sign-in otherwise wait a whole day.
                    withContext(Dispatchers.IO) { resumeAutomaticDownloadsAfterSignIn(context, profileId) }
                }
            ).also {
                it.setSessionHistoryStore(sessionHistoryStore)
                it.setLocalReadingSessionHistoryStore(localReadingSessionHistoryStore)
                it.setEpubTtsPlaybackCloser {
                    EpubTtsModuleImpl.stopAndAwait(context)
                }
            }
            return Dependencies(repository, sessionHistoryStore, coordinator)
        }
    }
}

internal fun audioPlaybackOpenerForRepositoryType(
    repositoryType: Class<*>,
    opener: suspend (ReaderState, Boolean) -> Boolean
): (suspend (ReaderState, Boolean) -> Boolean)? {
    val supportsAudiobookPlayback =
        BookOrbitRepository::class.java.isAssignableFrom(repositoryType) ||
        GrimmoryRepository::class.java.isAssignableFrom(repositoryType) ||
        AudiobookshelfRepository::class.java.isAssignableFrom(repositoryType) ||
        com.vangeaux.lagrange.provider.librarysource.LibrarySourceRepository::class.java.isAssignableFrom(repositoryType)
    return opener.takeIf { supportsAudiobookPlayback }
}
