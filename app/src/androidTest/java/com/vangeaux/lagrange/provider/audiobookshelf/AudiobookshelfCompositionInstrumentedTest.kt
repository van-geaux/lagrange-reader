package com.vangeaux.lagrange.provider.audiobookshelf

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vangeaux.lagrange.AuthenticatedAccountScopeStore
import com.vangeaux.lagrange.AuthenticationRequiredException
import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.CoverAspectRatio
import com.vangeaux.lagrange.HttpRequestException
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.PROVIDER_AUDIOBOOKSHELF
import com.vangeaux.lagrange.PROVIDER_GRIMMORY
import com.vangeaux.lagrange.ReaderLaunchMode
import com.vangeaux.lagrange.ReaderState
import com.vangeaux.lagrange.ServerCheckResult
import com.vangeaux.lagrange.audioPlaybackOpenerForRepositoryType
import com.vangeaux.lagrange.shouldUseReadiumEpubReader
import com.vangeaux.lagrange.seriesBookNeighbors
import com.vangeaux.lagrange.ServerProfile
import com.vangeaux.lagrange.ServerProfileStore
import com.vangeaux.lagrange.SessionState
import com.vangeaux.lagrange.UserFacingException
import com.vangeaux.lagrange.authenticatedAccountScope
import com.vangeaux.lagrange.downloadStorageScopeId
import com.vangeaux.lagrange.provider.resolveProviderAuthorModule
import com.vangeaux.lagrange.provider.resolveProviderCollectionCatalogModule
import com.vangeaux.lagrange.provider.resolveProviderDownloadModule
import com.vangeaux.lagrange.provider.resolveProviderLibraryModule
import com.vangeaux.lagrange.provider.resolveProviderLocalBooksModule
import com.vangeaux.lagrange.provider.resolveProviderReaderModule
import com.vangeaux.lagrange.provider.resolveProviderFeatureAvailability
import com.vangeaux.lagrange.provider.resolveProviderSeriesCatalogModule
import com.vangeaux.lagrange.provider.resolveProviderSmartScopeModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AudiobookshelfCompositionInstrumentedTest {
    @Test
    fun serverProbeLoginAndLibraryLoadUseComposedProviderModules() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"app":"audiobookshelf"}"""))
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-token","refreshToken":"refresh-token"}}"""))
        server.enqueue(MockResponse().setBody("""{"id":"user-1"}"""))
        server.enqueue(MockResponse().setBody("""{"libraries":[{"id":"lib-1","name":"Audiobooks","mediaType":"book"},{"id":"pod-1","name":"Podcasts","mediaType":"podcast"}]}"""))
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        try {
            repository.setServerUrl(server.url("/mount/").toString())
            assertEquals(ServerCheckResult.Reachable, repository.checkServer(server.url("/mount/").toString()))
            repository.login("reader", "password")
            val libraries = resolveProviderLibraryModule(repository).loadLibraries()
            assertEquals(listOf("lib-1"), libraries.map { it.id })

            assertEquals("/mount/status", server.takeRequest().path)
            val login = server.takeRequest()
            assertEquals("POST", login.method)
            assertEquals("/mount/login", login.path)
            assertEquals("true", login.getHeader("x-return-tokens"))
            assertEquals("reader", org.json.JSONObject(login.body.readUtf8()).getString("username"))
            val authenticatedProbe = server.takeRequest()
            assertEquals("/mount/api/me", authenticatedProbe.path)
            assertEquals("Bearer access-token", authenticatedProbe.getHeader("Authorization"))
            val librariesRequest = server.takeRequest()
            assertEquals("/mount/api/libraries", librariesRequest.path)
            assertEquals("Bearer access-token", librariesRequest.getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }


    @Test
    fun loginStoresStableScopeSoDownloadReachesProviderTransport() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-token","refreshToken":"refresh-token"}}"""))
        server.enqueue(MockResponse().setBody("""{"id":"user-1","username":"reader","email":"reader@example.test"}"""))
        server.enqueue(MockResponse().setResponseCode(500))
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val mount = "/mount/${java.util.UUID.randomUUID()}"
        val base = server.url("$mount/").toString()
        try {
            repository.setServerUrl(base)
            repository.login("reader", "password")

            val profile = requireNotNull(ServerProfileStore(context).active())
            assertEquals(
                authenticatedAccountScope(PROVIDER_AUDIOBOOKSHELF, "id:user-1"),
                AuthenticatedAccountScopeStore(context).read(profile.id)
            )
            assertTrue(
                "Authenticated login must establish a download account scope.",
                downloadStorageScopeId(context, base, profile.id) != null
            )

            val book = BookSummary(
                libraryId = "lib-1",
                id = "item-1",
                fileId = "ebook-1",
                title = "Ebook",
                filename = "book.epub",
                format = "epub",
                mediaKind = MediaKind.EPUB
            )
            val error = runCatching {
                resolveProviderDownloadModule(repository).downloadBook(
                    book,
                    storageScopeId = null,
                    onProgress = {}
                )
            }.exceptionOrNull()
            assertTrue(error is HttpRequestException)
            assertEquals(500, (error as HttpRequestException).code)

            assertEquals("$mount/login", server.takeRequest().path)
            assertEquals("$mount/api/me", server.takeRequest().path)
            val downloadRequest = server.takeRequest()
            assertEquals("GET", downloadRequest.method)
            assertEquals("$mount/api/items/item-1/ebook/ebook-1", downloadRequest.path)
            assertEquals("Bearer access-token", downloadRequest.getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun libraryCoverAspectRatioFlowsIntoCatalogBookSummary() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-token","refreshToken":"refresh-token"}}"""))
        server.enqueue(MockResponse().setBody("""{"id":"user-cover-ratio"}"""))
        server.enqueue(
            MockResponse().setBody(
                """{"libraries":[{"id":"library-square","name":"Square","mediaType":"book","settings":{"coverAspectRatio":1}}]}"""
            )
        )
        server.enqueue(
            MockResponse().setBody(
                """{"results":[{"id":"item-square","mediaType":"book","media":{"ebookFormat":"epub","numTracks":1,"numAudioFiles":1,"metadata":{"title":"Square Book"}}}],"total":1,"limit":20,"page":0}"""
            )
        )
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val profiles = ServerProfileStore(context)
        val previousProfile = profiles.active()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val mount = "/mount/${java.util.UUID.randomUUID()}"
        val base = server.url("$mount/").toString()
        var testProfileId: String? = null
        try {
            repository.setServerUrl(base)
            testProfileId = profiles.active()?.id
            repository.login("reader", "password")

            val library = repository.loadLibraries().single()
            val page = repository.loadBooksPage(library.id, 0)

            assertEquals(CoverAspectRatio.SQUARE, library.coverAspectRatio)
            assertEquals(CoverAspectRatio.SQUARE, page.items.single().coverAspectRatio)
            assertEquals(MediaKind.AUDIO, page.items.single().mediaKind)
            assertEquals("$mount/login", server.takeRequest().path)
            assertEquals("$mount/api/me", server.takeRequest().path)
            assertEquals("$mount/api/libraries", server.takeRequest().path)
            assertEquals(
                "$mount/api/libraries/library-square/items?limit=20&page=0&minified=1",
                server.takeRequest().path
            )
        } finally {
            cleanupTestProfile(context, repository, testProfileId, previousProfile)
            server.shutdown()
        }
    }

    @Test
    fun restoreFillsMissingAccountScopeFromAuthenticatedIdentity() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-token","refreshToken":"refresh-token"}}"""))
        server.enqueue(MockResponse().setBody("""{"id":"user-1"}"""))
        server.enqueue(MockResponse().setBody("""{"id":"user-1"}"""))
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val mount = "/restore/${java.util.UUID.randomUUID()}"
        val base = server.url("$mount/").toString()
        try {
            repository.setServerUrl(base)
            repository.login("reader", "password")
            val profile = requireNotNull(ServerProfileStore(context).active())
            AuthenticatedAccountScopeStore(context).clear(profile.id)

            assertTrue(repository.authModule.restoreCurrentProfileSession())
            assertEquals(
                authenticatedAccountScope(PROVIDER_AUDIOBOOKSHELF, "id:user-1"),
                AuthenticatedAccountScopeStore(context).read(profile.id)
            )
            assertEquals("$mount/login", server.takeRequest().path)
            assertEquals("$mount/api/me", server.takeRequest().path)
            assertEquals("$mount/api/me", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun sessionCheckWithoutStableIdentityClearsStoredTokensAndScope() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-token","refreshToken":"refresh-token"}}"""))
        server.enqueue(MockResponse().setBody("""{"id":"user-1"}"""))
        server.enqueue(MockResponse().setBody("""{"username":"reader"}"""))
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val mount = "/session-missing-id/${java.util.UUID.randomUUID()}"
        try {
            repository.setServerUrl(server.url("$mount/").toString())
            repository.login("reader", "password")
            val profile = requireNotNull(ServerProfileStore(context).active())
            val scopes = AuthenticatedAccountScopeStore(context)
            val tokens = EncryptedAudiobookshelfTokenStore(context)
            assertTrue(scopes.read(profile.id) != null)
            assertTrue(tokens.read(profile.id) != null)

            assertEquals(SessionState.Unauthenticated, repository.getSessionState())

            assertNull(scopes.read(profile.id))
            assertNull(tokens.read(profile.id))
            assertEquals("$mount/login", server.takeRequest().path)
            assertEquals("$mount/api/me", server.takeRequest().path)
            assertEquals("$mount/api/me", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun clearingSessionDeactivatesStableAccountScope() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-token","refreshToken":"refresh-token"}}"""))
        server.enqueue(MockResponse().setBody("""{"id":"user-1"}"""))
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val mount = "/clear/${java.util.UUID.randomUUID()}"
        try {
            repository.setServerUrl(server.url("$mount/").toString())
            repository.login("reader", "password")
            val profile = requireNotNull(ServerProfileStore(context).active())
            assertTrue(AuthenticatedAccountScopeStore(context).read(profile.id) != null)

            repository.authModule.clearSession()

            assertNull(AuthenticatedAccountScopeStore(context).read(profile.id))
            assertEquals("$mount/login", server.takeRequest().path)
            assertEquals("$mount/api/me", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun loginWithoutStableIdentityDoesNotKeepPreviousAccountScope() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-one","refreshToken":"refresh-one"}}"""))
        server.enqueue(MockResponse().setBody("""{"id":"user-1"}"""))
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-two","refreshToken":"refresh-two"}}"""))
        server.enqueue(MockResponse().setBody("""{"username":"reader"}"""))
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val mount = "/missing-id/${java.util.UUID.randomUUID()}"
        try {
            repository.setServerUrl(server.url("$mount/").toString())
            repository.login("reader", "password")
            val profile = requireNotNull(ServerProfileStore(context).active())

            val error = runCatching { repository.login("reader", "password") }.exceptionOrNull()

            assertTrue(error is UserFacingException)
            assertNull(AuthenticatedAccountScopeStore(context).read(profile.id))
            val tokenStore = EncryptedAudiobookshelfTokenStore(context)
            assertNull(tokenStore.read(profile.id))
            val requestsAfterFailure = server.requestCount
            assertEquals(SessionState.Unauthenticated, repository.getSessionState())
            assertEquals(requestsAfterFailure, server.requestCount)
            assertEquals("$mount/login", server.takeRequest().path)
            assertEquals("$mount/api/me", server.takeRequest().path)
            assertEquals("$mount/login", server.takeRequest().path)
            assertEquals("$mount/api/me", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun cancellationAfterTokenPersistenceClearsStoredTokensAndOldScope() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-new","refreshToken":"refresh-new"}}"""))
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val mount = "/cancel-after-login/${java.util.UUID.randomUUID()}"
        val profiles = ServerProfileStore(context)
        var loginJob: kotlinx.coroutines.Job? = null
        var activeProfile: ServerProfile? = null
        val storedTokens = mutableMapOf<String, AudiobookshelfTokens>()
        val tokenStore = object : AudiobookshelfTokenStore {
            override fun read(profileId: String) = synchronized(storedTokens) { storedTokens[profileId] }
            override fun write(profileId: String, tokens: AudiobookshelfTokens): Boolean {
                synchronized(storedTokens) { storedTokens[profileId] = tokens }
                loginJob?.cancel()
                return true
            }
            override fun clear(profileId: String) {
                synchronized(storedTokens) { storedTokens.remove(profileId) }
            }
        }
        try {
            repository.setServerUrl(server.url("$mount/").toString())
            val profile = requireNotNull(profiles.active())
            activeProfile = profile
            val scopes = AuthenticatedAccountScopeStore(context)
            scopes.writeAuthoritative(
                profileId = profile.id,
                providerId = PROVIDER_AUDIOBOOKSHELF,
                principal = "id:previous-user"
            )
            val authModule = AudiobookshelfAuthModuleImpl(context, OkHttpClient(), tokenStore)
            val job = launch(Dispatchers.Default, start = kotlinx.coroutines.CoroutineStart.LAZY) {
                authModule.login("reader", "password")
            }
            loginJob = job
            job.start()
            job.join()

            assertTrue(job.isCancelled)
            assertNull(tokenStore.read(profile.id))
            assertNull(scopes.read(profile.id))
            assertEquals(1, server.requestCount)
            assertEquals(
                "$mount/login",
                server.takeRequest(5, java.util.concurrent.TimeUnit.SECONDS)?.path
            )
        } finally {
            loginJob?.cancelAndJoin()
            activeProfile?.let {
                tokenStore.clear(it.id)
                AuthenticatedAccountScopeStore(context).deactivate(it.id)
            }
            server.shutdown()
        }
    }

    @Test
    fun failedIdentityProbeClearsSessionAndDeactivatesPreviousAccountScope() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-one","refreshToken":"refresh-one"}}"""))
        server.enqueue(MockResponse().setBody("""{"id":"user-1"}"""))
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-two","refreshToken":"refresh-two"}}"""))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val mount = "/probe-disconnect/${java.util.UUID.randomUUID()}"
        try {
            repository.setServerUrl(server.url("$mount/").toString())
            repository.login("reader", "password")
            val profile = requireNotNull(ServerProfileStore(context).active())

            val error = runCatching { repository.login("reader", "password") }.exceptionOrNull()

            assertTrue(error != null)
            assertNull(AuthenticatedAccountScopeStore(context).read(profile.id))
            assertTrue("Login and identity probe requests must reach the test server.", server.requestCount >= 4)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun cancelledIdentityProbeClearsStoredTokensAndDeactivatesScope() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-one","refreshToken":"refresh-one"}}"""))
        server.enqueue(MockResponse().setBody("""{"id":"user-1"}"""))
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val mount = "/cancel-probe/${java.util.UUID.randomUUID()}"
        val probeEntered = java.util.concurrent.CountDownLatch(1)
        val releaseProbe = java.util.concurrent.CountDownLatch(1)
        var loginJob: kotlinx.coroutines.Job? = null
        try {
            repository.setServerUrl(server.url("$mount/").toString())
            repository.login("reader", "password")
            val profile = requireNotNull(ServerProfileStore(context).active())
            val scopes = AuthenticatedAccountScopeStore(context)
            val tokenStore = EncryptedAudiobookshelfTokenStore(context)
            assertTrue(scopes.read(profile.id) != null)
            assertTrue(tokenStore.read(profile.id) != null)
            assertEquals("$mount/login", server.takeRequest().path)
            assertEquals("$mount/api/me", server.takeRequest().path)

            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                    "$mount/login" -> MockResponse().setBody(
                        """{"user":{"accessToken":"access-two","refreshToken":"refresh-two"}}"""
                    )
                    "$mount/api/me" -> {
                        probeEntered.countDown()
                        releaseProbe.await(10, java.util.concurrent.TimeUnit.SECONDS)
                        MockResponse().setBody("""{"id":"user-2"}""")
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
            loginJob = launch(Dispatchers.IO) { repository.login("reader", "password") }
            assertTrue(probeEntered.await(5, java.util.concurrent.TimeUnit.SECONDS))

            loginJob.cancel()
            releaseProbe.countDown()
            loginJob.join()

            assertTrue(loginJob.isCancelled)
            assertNull(scopes.read(profile.id))
            assertNull(tokenStore.read(profile.id))
        } finally {
            releaseProbe.countDown()
            loginJob?.cancelAndJoin()
            server.shutdown()
        }
    }

    @Test
    fun failedIdentityProbeAfterProfileSwitchOnlyCleansInitiatingProfile() = runBlocking {
        val server = MockWebServer()
        val mount = "/profile-switch/${java.util.UUID.randomUUID()}"
        val profileSwitchProbeEntered = java.util.concurrent.CountDownLatch(1)
        val releaseProfileSwitchProbe = java.util.concurrent.CountDownLatch(1)
        val loginRequests = java.util.concurrent.atomic.AtomicInteger()
        val identityRequests = java.util.concurrent.atomic.AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "$mount/login" -> {
                    val access = if (loginRequests.incrementAndGet() == 1) "access-one" else "access-two"
                    MockResponse().setBody("""{"user":{"accessToken":"$access","refreshToken":"refresh-$access"}}""")
                }
                "$mount/api/me" -> if (identityRequests.incrementAndGet() == 1) {
                    MockResponse().setBody("""{"id":"user-one"}""")
                } else {
                    profileSwitchProbeEntered.countDown()
                    releaseProfileSwitchProbe.await(10, java.util.concurrent.TimeUnit.SECONDS)
                    MockResponse().setBody("""{"id":"user-two"}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        var loginError: Throwable? = null
        var loginJob: kotlinx.coroutines.Job? = null
        try {
            repository.setServerUrl(server.url("$mount/").toString())
            repository.login("reader", "password")
            val initiatingProfile = requireNotNull(ServerProfileStore(context).active())
            val otherProfile = ServerProfile(
                id = "other-${java.util.UUID.randomUUID()}",
                serverUrl = "https://grimmory.example",
                providerId = PROVIDER_GRIMMORY,
                displayName = "Grimmory"
            )
            val profiles = ServerProfileStore(context)
            profiles.upsert(otherProfile, makeActive = false)
            val scopes = AuthenticatedAccountScopeStore(context)
            val otherScope = scopes.writeAuthoritative(
                profileId = otherProfile.id,
                providerId = PROVIDER_GRIMMORY,
                principal = "id:grimmory-user"
            )

            loginJob = launch(Dispatchers.IO) {
                try {
                    repository.login("reader", "password")
                } catch (error: Throwable) {
                    loginError = error
                }
            }
            assertTrue(profileSwitchProbeEntered.await(5, java.util.concurrent.TimeUnit.SECONDS))
            assertEquals("$mount/login", server.takeRequest(5, java.util.concurrent.TimeUnit.SECONDS)?.path)
            assertEquals("$mount/api/me", server.takeRequest(5, java.util.concurrent.TimeUnit.SECONDS)?.path)
            profiles.markActive(otherProfile.id)
            releaseProfileSwitchProbe.countDown()
            loginJob.join()

            assertTrue(loginError is AuthenticationRequiredException)
            assertNull(scopes.read(initiatingProfile.id))
            assertEquals(otherScope, scopes.read(otherProfile.id))
            assertNull(EncryptedAudiobookshelfTokenStore(context).read(initiatingProfile.id))
        } finally {
            releaseProfileSwitchProbe.countDown()
            loginJob?.cancelAndJoin()
            server.shutdown()
        }
    }

    @Test
    fun detailForSelectedFilePreservesReaderKindAndIdentityForMixedItem() = runBlocking {
        val fixture = """{"id":"item-1","mediaType":"book","media":{"duration":120,"metadata":{"title":"Mixed Item"},"tracks":[{"ino":"audio-1","duration":120,"metadata":{"filename":"book.m4b","format":"m4b","size":4096}}],"ebookFile":{"ino":"ebook-1","ebookFormat":"epub","metadata":{"filename":"book.epub","size":2048}}}}"""
        val requestPaths = java.util.Collections.synchronizedList(mutableListOf<String>())
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requestPaths += request.path.orEmpty()
                return when {
                    request.method == "POST" && request.path?.endsWith("/login") == true ->
                        MockResponse().setBody("""{"user":{"accessToken":"access-token","refreshToken":"refresh-token"}}""")
                    request.method == "GET" && request.path?.endsWith("/api/me") == true ->
                        MockResponse().setBody("""{"id":"reader-id"}""")
                    request.method == "GET" && request.path?.contains("/api/items/item-1?") == true ->
                        MockResponse().setBody(fixture)
                    request.method == "GET" && request.path?.endsWith("/api/me/progress/item-1") == true ->
                        MockResponse().setResponseCode(404)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val profiles = ServerProfileStore(context)
        val previousProfile = profiles.active()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val readerModule = resolveProviderReaderModule(repository)
        val base = server.url("/reader-route/${java.util.UUID.randomUUID()}/").toString()
        var testProfileId: String? = null
        try {
            repository.setServerUrl(base)
            testProfileId = profiles.active()?.id
            repository.login("reader", "password")
            val catalogItem = audiobookshelfBookSummary(
                "lib-1",
                org.json.JSONObject(
                    """{"id":"item-1","mediaType":"book","media":{"ebookFormat":"epub","numTracks":1,"numAudioFiles":1,"metadata":{"title":"Mixed Item"}}}"""
                ),
                base
            )!!
            val defaultDetail = requireNotNull(repository.loadBookDetail(catalogItem))
            assertEquals(MediaKind.AUDIO, defaultDetail.book.mediaKind)
            assertEquals("audio-1", defaultDetail.book.fileId)
            assertEquals("m4b", defaultDetail.book.format)
            assertTrue(defaultDetail.book.streamUrl!!.endsWith("/api/items/item-1/file/audio-1"))

            val selectedEpub = BookSummary(
                libraryId = "lib-1",
                id = "item-1",
                fileId = "ebook-1",
                title = "Mixed Item",
                filename = "book.epub",
                format = "epub",
                mediaKind = MediaKind.EPUB
            )
            val epubDetail = requireNotNull(repository.loadBookDetail(selectedEpub))
            assertEquals(MediaKind.EPUB, epubDetail.book.mediaKind)
            assertEquals("ebook-1", epubDetail.book.fileId)
            assertEquals("epub", epubDetail.book.format)

            val selectedAudio = epubDetail.availableFiles.single { it.mediaKind == MediaKind.AUDIO }.book
            val audioDetail = requireNotNull(repository.loadBookDetail(selectedAudio))
            assertEquals(MediaKind.AUDIO, audioDetail.book.mediaKind)
            assertEquals("audio-1", audioDetail.book.fileId)
            assertEquals("m4b", audioDetail.book.format)
            assertTrue(audioDetail.book.streamUrl!!.endsWith("/api/items/item-1/file/audio-1"))

            val downloadedEpub = java.io.File.createTempFile("audiobookshelf-reader-", ".epub", context.cacheDir)
            downloadedEpub.writeBytes(byteArrayOf(1))
            try {
                val epubState = readerModule.buildReaderState(
                    selectedEpub.copy(localPath = downloadedEpub.absolutePath),
                    localOnly = false
                )
                assertEquals(MediaKind.EPUB, epubState.book.mediaKind)
                assertEquals("ebook-1", epubState.book.fileId)
                assertEquals("epub", epubState.book.format)
                assertEquals(downloadedEpub.canonicalFile, epubState.localFile?.canonicalFile)
                assertTrue(epubState.audioFiles.isEmpty())
                assertTrue(shouldUseReadiumEpubReader(epubState.book.mediaKind))

                repository.saveActiveReader(
                    selectedEpub.copy(localPath = downloadedEpub.absolutePath),
                    ReaderLaunchMode.NORMAL
                )
                val restoredEpubState = requireNotNull(repository.restoreActiveReaderState(localOnly = false))
                assertEquals(MediaKind.EPUB, restoredEpubState.book.mediaKind)
                assertEquals("ebook-1", restoredEpubState.book.fileId)
                assertEquals("epub", restoredEpubState.book.format)
                assertEquals(downloadedEpub.canonicalFile, restoredEpubState.localFile?.canonicalFile)

                val remoteEpubState = readerModule.buildReaderState(
                    selectedEpub,
                    localOnly = false,
                    serverProgressFetched = true
                )
                assertEquals("ebook-1", remoteEpubState.book.fileId)
                assertEquals(
                    audiobookshelfDownloadEndpoint(base, "item-1", "ebook-1", MediaKind.EPUB),
                    remoteEpubState.book.downloadUrl
                )
                assertEquals(remoteEpubState.book.downloadUrl, remoteEpubState.remotePublicationUrl)
                assertNull(remoteEpubState.localFile)

                val missingOfflineEbook = runCatching {
                    readerModule.buildReaderState(selectedEpub, localOnly = true)
                }.exceptionOrNull()
                assertTrue(missingOfflineEbook is UserFacingException)
                assertTrue(requestPaths.none { it.contains("/api/items/item-1/ebook/") || it.contains("/file/") })

                val downloadedPdf = java.io.File.createTempFile("audiobookshelf-reader-", ".pdf", context.cacheDir)
                downloadedPdf.writeBytes(byteArrayOf(1))
                try {
                    val pdf = selectedEpub.copy(
                        fileId = "ebook-pdf-1",
                        filename = "book.pdf",
                        format = "pdf",
                        mediaKind = MediaKind.PDF,
                        localPath = downloadedPdf.absolutePath
                    )
                    val pdfState = readerModule.buildReaderState(pdf, localOnly = true)
                    assertEquals(MediaKind.PDF, pdfState.book.mediaKind)
                    assertEquals("ebook-pdf-1", pdfState.book.fileId)
                    assertEquals(downloadedPdf.canonicalFile, pdfState.localFile?.canonicalFile)
                } finally {
                    downloadedPdf.delete()
                }

                val audioState = readerModule.buildReaderState(selectedAudio, localOnly = false)
                assertEquals(MediaKind.AUDIO, audioState.book.mediaKind)
                assertEquals("audio-1", audioState.book.fileId)
                assertEquals("m4b", audioState.book.format)
                assertTrue(audioState.streamUrl!!.endsWith("/api/items/item-1/file/audio-1"))
                assertEquals("audio-1", audioState.audioFiles.single().fileId)
                assertFalse(shouldUseReadiumEpubReader(audioState.book.mediaKind))
                var openedAudioState: ReaderState? = null
                val audioOpener = requireNotNull(
                    audioPlaybackOpenerForRepositoryType(AudiobookshelfRepository::class.java) { state, _ ->
                        openedAudioState = state
                        true
                    }
                )
                assertTrue(audioOpener(audioState, true))
                assertEquals("audio-1", openedAudioState?.book?.fileId)
                assertTrue(openedAudioState?.streamUrl!!.endsWith("/api/items/item-1/file/audio-1"))

                val selectedSquareAudio = selectedAudio.copy(coverAspectRatio = CoverAspectRatio.SQUARE)
                repository.saveActiveReader(selectedSquareAudio, ReaderLaunchMode.NORMAL)
                val restoredAudioState = requireNotNull(repository.restoreActiveReaderState(localOnly = false))
                assertEquals(MediaKind.AUDIO, restoredAudioState.book.mediaKind)
                assertEquals("audio-1", restoredAudioState.book.fileId)
                assertEquals("m4b", restoredAudioState.book.format)
                assertEquals(CoverAspectRatio.SQUARE, restoredAudioState.book.coverAspectRatio)
                assertTrue(restoredAudioState.streamUrl!!.endsWith("/api/items/item-1/file/audio-1"))
            } finally {
                downloadedEpub.delete()
            }
        } finally {
            cleanupTestProfile(context, repository, testProfileId, previousProfile)
            server.shutdown()
        }
    }

    @Test
    fun unsupportedLocalBooksCapabilityFailsExplicitlyInsteadOfReturningEmptySuccess() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val error = runCatching {
            resolveProviderLocalBooksModule(repository).loadLocalBooks()
        }.exceptionOrNull()
        assertEquals(true, error is UnsupportedOperationException)
        assertEquals(
            "Audiobookshelf Local Books and offline media are not available in this integration.",
            error?.message
        )
    }

    @Test
    fun unsupportedCatalogModulesFailExplicitlyInsteadOfReturningEmptySuccess() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val errors = listOf(
            runCatching { resolveProviderSmartScopeModule(repository).loadSmartScopes() }.exceptionOrNull(),
            runCatching { resolveProviderCollectionCatalogModule(repository).loadCollections() }.exceptionOrNull(),
            runCatching { resolveProviderCollectionCatalogModule(repository).loadBooksPage("collection-1", 0) }.exceptionOrNull(),
            runCatching { resolveProviderAuthorModule(repository).loadAuthorsCatalog(null, 0) }.exceptionOrNull(),
            runCatching { resolveProviderAuthorModule(repository).loadAuthorBooks("author-1", 0) }.exceptionOrNull(),
            runCatching { resolveProviderSeriesCatalogModule(repository).loadSeriesCatalog(com.vangeaux.lagrange.SeriesCatalogFilter(), 0) }.exceptionOrNull()
        )
        assertTrue(errors.all { it is UnsupportedOperationException })
    }

    @Test
    fun selectedEpubReaderReusesProgressFetchedByCoordinator() = runBlocking {
        val fixture = """{"id":"item-1","mediaType":"book","media":{"duration":120,"metadata":{"title":"Mixed Item"},"tracks":[{"ino":"audio-1","duration":120,"metadata":{"filename":"book.m4b","format":"m4b","size":4096}}],"ebookFile":{"ino":"ebook-1","ebookFormat":"epub","metadata":{"filename":"book.epub","size":2048}}}}"""
        val progressRequests = java.util.concurrent.atomic.AtomicInteger()
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.method == "POST" && request.path?.endsWith("/login") == true ->
                    MockResponse().setBody("""{"user":{"accessToken":"access-token","refreshToken":"refresh-token"}}""")
                request.method == "GET" && request.path?.endsWith("/api/me") == true ->
                    MockResponse().setBody("""{"id":"reader-id"}""")
                request.method == "GET" && request.path?.contains("/api/items/item-1?") == true ->
                    MockResponse().setBody(fixture)
                request.method == "GET" && request.path?.endsWith("/api/me/progress/item-1") == true -> {
                    progressRequests.incrementAndGet()
                    MockResponse().setResponseCode(404)
                }
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val profiles = ServerProfileStore(context)
        val previousProfile = profiles.active()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val base = server.url("/reader-progress/${java.util.UUID.randomUUID()}/").toString()
        var testProfileId: String? = null
        val downloadedEpub = java.io.File.createTempFile("audiobookshelf-progress-", ".epub", context.cacheDir)
        downloadedEpub.writeBytes(byteArrayOf(1))
        try {
            repository.setServerUrl(base)
            testProfileId = profiles.active()?.id
            repository.login("reader", "password")
            val selectedEpub = BookSummary(
                libraryId = "lib-1",
                id = "item-1",
                fileId = "ebook-1",
                title = "Mixed Item",
                filename = "book.epub",
                format = "epub",
                mediaKind = MediaKind.EPUB,
                localPath = downloadedEpub.absolutePath
            )
            val readerModule = resolveProviderReaderModule(repository)
            val detail = requireNotNull(repository.loadBookDetail(selectedEpub))

            val progressBook = readerModule.loadReaderProgress(selectedEpub, detail.availableFiles)
            assertEquals(1, progressRequests.get())
            val readerState = readerModule.buildReaderState(
                progressBook,
                localOnly = false,
                serverProgressFetched = true
            )

            assertEquals(1, progressRequests.get())
            assertEquals("ebook-1", readerState.book.fileId)
            assertEquals(MediaKind.EPUB, readerState.book.mediaKind)
            assertEquals(downloadedEpub.canonicalFile, readerState.localFile?.canonicalFile)

            val selectedAudio = detail.availableFiles.single { it.mediaKind == MediaKind.AUDIO }.book
            val audioProgress = readerModule.loadReaderProgress(selectedAudio, detail.availableFiles)
            assertEquals(2, progressRequests.get())
            val audioState = readerModule.buildReaderState(
                audioProgress,
                localOnly = false,
                serverProgressFetched = true
            )
            assertEquals(2, progressRequests.get())
            assertEquals("audio-1", audioState.book.fileId)
            assertEquals(MediaKind.AUDIO, audioState.book.mediaKind)
            assertTrue(audioState.streamUrl!!.endsWith("/api/items/item-1/file/audio-1"))
        } finally {
            downloadedEpub.delete()
            cleanupTestProfile(context, repository, testProfileId, previousProfile)
            server.shutdown()
        }
    }

    @Test
    fun seriesDetailLoadsAuthenticatedOrderedBookPagesAndFinishedState() = runBlocking {
        val server = MockWebServer()
        val items = (1..41).map { index ->
            org.json.JSONObject()
                .put("id", "item-$index")
                .put("mediaType", "book")
                .put(
                    "media",
                    org.json.JSONObject().put(
                        "metadata",
                        org.json.JSONObject()
                            .put("title", "Book $index")
                            .put(
                                "series",
                                org.json.JSONObject()
                                    .put("id", "series-1")
                                    .put("name", "Saga")
                                    .put("sequence", index.toString())
                            )
                    )
                )
        }
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-token","refreshToken":"refresh-token"}}"""))
        server.enqueue(MockResponse().setBody("""{"id":"reader-id"}"""))
        server.enqueue(
            MockResponse().setBody(
                org.json.JSONObject()
                    .put("id", "series-1")
                    .put("name", "Saga")
                    .put(
                        "progress",
                        org.json.JSONObject()
                            .put("libraryItemIds", org.json.JSONArray((1..41).map { "item-$it" }))
                            .put("libraryItemIdsFinished", org.json.JSONArray().put("item-41"))
                            .put("isFinished", false)
                    )
                    .toString()
            )
        )
        fun pageResponse(page: Int, pageItems: List<org.json.JSONObject>) =
            org.json.JSONObject()
                .put("results", org.json.JSONArray(pageItems))
                .put("total", 41)
                .put("limit", 40)
                .put("page", page)
                .toString()
        server.enqueue(MockResponse().setBody(pageResponse(0, items.take(40))))
        server.enqueue(MockResponse().setBody(pageResponse(1, items.drop(40))))
        server.start()

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val profiles = ServerProfileStore(context)
        val previousProfile = profiles.active()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val mount = "/series/${java.util.UUID.randomUUID()}"
        var testProfileId: String? = null
        try {
            repository.setServerUrl(server.url("$mount/").toString())
            testProfileId = profiles.active()?.id
            repository.login("reader", "password")
            repository.setSelectedLibraryId("lib-1")
            val availability = resolveProviderFeatureAvailability(repository)
            assertFalse(availability.seriesCatalog)
            assertTrue(availability.seriesDetail)

            val result = runCatching {
                resolveProviderSeriesCatalogModule(repository).loadSeriesDetail("series-1", "lib-1")
            }
            assertTrue("Audiobookshelf series detail should be available for a selected library.", result.isSuccess)
            val detail = requireNotNull(result.getOrNull())
            assertEquals("Saga", detail.name)
            assertEquals(41, detail.bookCount)
            assertEquals(1, detail.readCount)
            assertEquals(41, detail.books.size)
            assertEquals("item-1", detail.books.first().id)
            assertEquals("item-41", detail.books.last().id)
            assertEquals(1.0, detail.books.first().seriesIndex!!, 0.0)
            assertEquals(41.0, detail.books.last().seriesIndex!!, 0.0)
            assertTrue(detail.books.last().isRead)
            val neighbors = seriesBookNeighbors(detail.books[19], detail.books)
            assertEquals("item-19", neighbors.previous?.id)
            assertEquals("item-21", neighbors.next?.id)

            assertEquals("$mount/login", server.takeRequest().path)
            assertEquals("$mount/api/me", server.takeRequest().path)
            val seriesRequest = server.takeRequest()
            assertEquals("$mount/api/libraries/lib-1/series/series-1", seriesRequest.requestUrl?.encodedPath)
            assertEquals("progress", seriesRequest.requestUrl?.queryParameter("include"))
            assertEquals("Bearer access-token", seriesRequest.getHeader("Authorization"))
            repeat(2) { page ->
                val request = server.takeRequest()
                assertEquals("$mount/api/libraries/lib-1/items", request.requestUrl?.encodedPath)
                assertEquals(page.toString(), request.requestUrl?.queryParameter("page"))
                assertEquals("sequence", request.requestUrl?.queryParameter("sort"))
                assertEquals("0", request.requestUrl?.queryParameter("desc"))
                assertEquals("series.c2VyaWVzLTE=", request.requestUrl?.queryParameter("filter"))
                assertEquals("Bearer access-token", request.getHeader("Authorization"))
            }
        } finally {
            cleanupTestProfile(context, repository, testProfileId, previousProfile)
            server.shutdown()
        }
    }

    @Test
    fun seriesDetailPropagatesProviderHttpFailureThroughComposedModule() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"user":{"accessToken":"access-token","refreshToken":"refresh-token"}}"""))
        server.enqueue(MockResponse().setBody("""{"id":"reader-id"}"""))
        server.enqueue(MockResponse().setResponseCode(503))
        server.start()

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val profiles = ServerProfileStore(context)
        val previousProfile = profiles.active()
        val repository = AudiobookshelfRepository(context, OkHttpClient())
        val mount = "/series-error/${java.util.UUID.randomUUID()}"
        var testProfileId: String? = null
        try {
            repository.setServerUrl(server.url("$mount/").toString())
            testProfileId = profiles.active()?.id
            repository.login("reader", "password")

            val error = runCatching {
                resolveProviderSeriesCatalogModule(repository).loadSeriesDetail("series-1", "lib-1")
            }.exceptionOrNull()

            assertTrue(error is AudiobookshelfHttpException)
            assertEquals(503, (error as AudiobookshelfHttpException).statusCode)
            assertEquals("$mount/login", server.takeRequest().path)
            assertEquals("$mount/api/me", server.takeRequest().path)
            val seriesRequest = server.takeRequest()
            assertEquals("$mount/api/libraries/lib-1/series/series-1", seriesRequest.requestUrl?.encodedPath)
            assertEquals("progress", seriesRequest.requestUrl?.queryParameter("include"))
            assertEquals("Bearer access-token", seriesRequest.getHeader("Authorization"))
        } finally {
            cleanupTestProfile(context, repository, testProfileId, previousProfile)
            server.shutdown()
        }
    }

    private suspend fun cleanupTestProfile(
        context: android.content.Context,
        repository: AudiobookshelfRepository,
        testProfileId: String?,
        previousProfile: ServerProfile?
    ) {
        val profiles = ServerProfileStore(context)
        testProfileId?.let { profileId ->
            profiles.markActive(profileId)
            repository.clearActiveReader()
            EncryptedAudiobookshelfTokenStore(context).clear(profileId)
            AuthenticatedAccountScopeStore(context).clear(profileId)
            profiles.remove(profileId)
        }
        if (previousProfile != null) {
            profiles.upsert(previousProfile, makeActive = true)
        } else {
            context.getSharedPreferences("server_profiles", android.content.Context.MODE_PRIVATE)
                .edit()
                .remove("active_profile_id")
                .apply()
        }
    }

}
