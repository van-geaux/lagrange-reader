package com.vangeaux.lagrange

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.IBinder
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AudiobookForegroundLifecycleInstrumentedTest {
    @Before
    fun isolateBrowserStartupFromPersistedReaderRestoration() {
        MainActivityGraphProvider.testFactory = {
            AppGraph(AppCoordinator(InstrumentedFakeDataSource(), Dispatchers.Main))
        }
    }

    @After
    fun restoreBrowserGraph() {
        MainActivityGraphProvider.testFactory = null
    }

    @Test
    fun localServiceRegistersLibrarySessionWithoutExternalController() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<BookOrbitApplication>()
        val binding = bindLocalService(application)
        try {
            assertTrue(binding.binder.librarySessionIsRegistered())
            assertEquals(1, binding.binder.serviceSessionCount())
        } finally {
            application.unbindService(binding.connection)
        }
    }

    @Test
    fun forwardingPlayerDeliversPlaybackCallbacksBeyondOnEvents() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<BookOrbitApplication>()
        val fixture = fixture(application)
        val forwarding = withContext(Dispatchers.Main.immediate) {
            LagrangeLibrarySessionPlayer(ExoPlayer.Builder(application).build())
        }
        val callbackLatch = CountDownLatch(3)
        var isPlayingCallback = false
        var playbackStateCallback = false
        var playWhenReadyCallback = false
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && !isPlayingCallback) {
                    isPlayingCallback = true
                    callbackLatch.countDown()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (!playbackStateCallback) {
                    playbackStateCallback = true
                    callbackLatch.countDown()
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady && !playWhenReadyCallback) {
                    playWhenReadyCallback = true
                    callbackLatch.countDown()
                }
            }
        }
        try {
            withContext(Dispatchers.Main.immediate) {
                forwarding.addListener(listener)
                forwarding.setMediaItem(MediaItem.fromUri(Uri.fromFile(fixture)))
                forwarding.prepare()
                forwarding.play()
            }
            assertTrue(callbackLatch.await(15L, TimeUnit.SECONDS))
            assertTrue(isPlayingCallback)
            assertTrue(playbackStateCallback)
            assertTrue(playWhenReadyCallback)
        } finally {
            withContext(Dispatchers.Main.immediate) { forwarding.release() }
        }
    }

    @Test
    fun playbackEventuallyOwnsForegroundStateAfterLocalFixtureStarts() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<BookOrbitApplication>()
        val fixture = fixture(application)
        val binding = bindLocalService(application)
        val activity = ActivityScenario.launch(MainActivity::class.java)
        try {
            val result = application.audioPlaybackController.open(
                book = fixtureBook(fixture),
                file = fixture,
                initialPositionMs = 0L,
                launchMode = ReaderLaunchMode.NORMAL,
                playWhenReady = true
            )
            assertTrue(result is ReadiumAudioOpenResult.Opened)
            awaitForeground(binding)
        } finally {
            application.audioPlaybackController.close()
            activity.close()
            application.unbindService(binding.connection)
        }
    }

    @Test
    fun closeReopenAndErrorRecoveryReplaceSessionsWithoutLeakingRegistration() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<BookOrbitApplication>()
        val fixture = fixture(application)
        val binding = bindLocalService(application)
        val book = fixtureBook(fixture)
        val activity = ActivityScenario.launch(MainActivity::class.java)
        try {
            assertTrue(application.audioPlaybackController.open(
                book = book,
                file = fixture,
                initialPositionMs = 0L,
                launchMode = ReaderLaunchMode.NORMAL,
                playWhenReady = true
            ) is ReadiumAudioOpenResult.Opened)
            awaitForeground(binding)
            val first = requireNotNull(binding.binder.session.value)

            application.audioPlaybackController.close()
            withTimeout(5_000L) {
                while (binding.binder.session.value != null) delay(50L)
            }
            // Media3 may retain foreground state briefly after close for user engagement.
            // Session clearance, not immediate foreground demotion, is the close contract.

            assertTrue(application.audioPlaybackController.open(
                book = book,
                file = fixture,
                initialPositionMs = 0L,
                launchMode = ReaderLaunchMode.NORMAL,
                playWhenReady = true
            ) is ReadiumAudioOpenResult.Opened)
            awaitForeground(binding)
            val reopened = requireNotNull(binding.binder.session.value)
            assertNotSame(first, reopened)

            val invalidFile = File.createTempFile("issue-379-invalid-", ".m4b", application.cacheDir)
            invalidFile.writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03))
            val failedAttempt = try {
                runCatching {
                    application.audioPlaybackController.open(
                        book = book.copy(id = "issue-379-error-recovery"),
                        file = invalidFile,
                        initialPositionMs = 0L,
                        launchMode = ReaderLaunchMode.NORMAL,
                        playWhenReady = false
                    )
                }
            } finally {
                invalidFile.delete()
            }
            // Readium may reject invalid metadata with a platform exception rather than Error.
            assertTrue(failedAttempt.isFailure || failedAttempt.getOrNull() is ReadiumAudioOpenResult.Error)
            assertSame(reopened, requireNotNull(binding.binder.session.value))

            val replacementBook = book.copy(id = "issue-379-replacement")
            assertTrue(application.audioPlaybackController.open(
                book = replacementBook,
                file = fixture,
                initialPositionMs = 0L,
                launchMode = ReaderLaunchMode.NORMAL,
                playWhenReady = true
            ) is ReadiumAudioOpenResult.Opened)
            awaitForeground(binding)
            assertNotSame(reopened, requireNotNull(binding.binder.session.value))
            assertTrue(binding.binder.librarySessionIsRegistered())
            assertEquals(1, binding.binder.serviceSessionCount())
        } finally {
            application.audioPlaybackController.close()
            activity.close()
            application.unbindService(binding.connection)
        }
    }

    private suspend fun awaitForeground(binding: Binding) {
        withTimeout(15_000L) {
            while (withContext(Dispatchers.Main.immediate) {
                !binding.binder.servicePlaybackOngoing() ||
                    binding.binder.session.value?.player?.isPlaying != true
            }) delay(50L)
        }
        assertTrue(withContext(Dispatchers.Main.immediate) {
            binding.binder.servicePlaybackOngoing()
        })
    }

    private suspend fun bindLocalService(application: BookOrbitApplication): Binding {
        val result = CompletableDeferred<Binding>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                result.complete(Binding(this, service as ReadiumAudioPlaybackService.Binder))
            }

            override fun onServiceDisconnected(name: ComponentName?) = Unit
        }
        val intent = Intent(application, ReadiumAudioPlaybackService::class.java)
            .setAction(ReadiumAudioPlaybackService.SERVICE_INTERFACE)
        assertTrue(application.bindService(intent, connection, Context.BIND_AUTO_CREATE))
        return withTimeout(5_000L) { result.await() }
    }

    private fun fixture(application: BookOrbitApplication): File {
        val file = File(requireNotNull(application.getExternalFilesDir(null)), FIXTURE_NAME)
        assumeTrue("Push $FIXTURE_NAME into app external-files before instrumentation.", file.isFile)
        return file
    }

    private fun fixtureBook(file: File): BookSummary = BookSummary(
        libraryId = "fixture-library",
        id = "issue-379-fixture",
        fileId = "issue-379-fixture-m4b",
        title = "Issue 379 fixture",
        format = "m4b",
        mediaKind = MediaKind.AUDIO,
        localPath = file.absolutePath
    )

    private data class Binding(
        val connection: ServiceConnection,
        val binder: ReadiumAudioPlaybackService.Binder
    )

    private companion object {
        const val FIXTURE_NAME = "readium-audio-sample.m4b"
    }
}
