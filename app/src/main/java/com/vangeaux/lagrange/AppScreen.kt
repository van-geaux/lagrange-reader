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
        val providerId: String = ""
    ) : AppScreen
    data class Login(
        val serverUrl: String,
        val providerId: String = PROVIDER_BOOKORBIT,
        val message: String? = null,
        val isSubmitting: Boolean = false,
        val serverSignIn: ServerSignInState? = null,
        val oidcSignIn: OidcSignInState? = null,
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

data class ServerSignInState(
    val isVerifying: Boolean = false,
    val error: String? = null
)

data class OidcSignInState(
    val providers: List<BookOrbitOidcProvider> = emptyList(),
    val isLoading: Boolean = false,
    val isExchanging: Boolean = false,
    val transaction: BookOrbitOidcTransaction? = null,
    val error: String? = null
)
