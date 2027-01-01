package com.vangeaux.lagrange

sealed interface AppScreen {
    data object Loading : AppScreen
    data class Startup(
        val message: String = "Connecting…"
    ) : AppScreen
    data class ServerSetup(
        val serverUrl: String = "",
        val serverName: String = "",
        val message: String? = null,
        val providerId: String = "",
        val returnProfileId: String? = null,
        val editingProfileId: String? = null
    ) : AppScreen
    data class Login(
        val serverUrl: String,
        val providerId: String = PROVIDER_BOOKORBIT,
        val message: String? = null,
        val isSubmitting: Boolean = false,
        val serverSignIn: ServerSignInState? = null,
        val oidcSignIn: OidcSignInState? = null,
        val oidcSignInAvailable: Boolean = false,
        val savedUsername: String? = null,
        val savedPassword: String? = null,
        val rememberCredentials: Boolean = false,
        /** The active profile has a synced account whose offline library can be opened. */
        val offlineLibraryAvailable: Boolean = false
    ) : AppScreen

    data class Browser(
        val browserState: BrowserState
    ) : AppScreen

    data class ReaderLoading(
        val book: BookSummary,
        val launchMode: ReaderLaunchMode = ReaderLaunchMode.NORMAL
    ) : AppScreen

    data class Reader(
        val readerState: ReaderState
    ) : AppScreen
}

/**
 * The screen without its download progress. Workers report progress several times a second and
 * only the progress displays show it, so the activity sends it apart ([downloadProgress]) and a
 * tick no longer recomposes, and on e-ink refreshes, the whole library screen.
 */
internal fun AppScreen.withoutDownloadProgress(): AppScreen =
    if (this is AppScreen.Browser && browserState.downloadProgressByFileId.isNotEmpty()) {
        copy(browserState = browserState.copy(downloadProgressByFileId = emptyMap()))
    } else {
        this
    }

internal fun AppScreen.downloadProgress(): Map<String, Float> =
    (this as? AppScreen.Browser)?.browserState?.downloadProgressByFileId.orEmpty()

data class ServerSignInState(
    val isVerifying: Boolean = false,
    val error: String? = null
)

internal fun shouldShowProviderOidcSignIn(providerId: String, audiobookshelfOidcAvailable: Boolean): Boolean =
    providerId == PROVIDER_BOOKORBIT || providerId == PROVIDER_GRIMMORY ||
        (providerId == PROVIDER_AUDIOBOOKSHELF && audiobookshelfOidcAvailable)

data class OidcSignInState(
    val providers: List<BookOrbitOidcProvider> = emptyList(),
    val isLoading: Boolean = false,
    val isExchanging: Boolean = false,
    val transaction: BookOrbitOidcTransaction? = null,
    val error: String? = null
)
