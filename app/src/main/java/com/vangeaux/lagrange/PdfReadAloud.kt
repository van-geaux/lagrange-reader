package com.vangeaux.lagrange

import android.app.AlertDialog
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.vangeaux.lagrange.epubtts.EpubTtsModuleImpl
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.readium.navigator.media.tts.android.AndroidTtsEngine
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator

/** The page a read-aloud locator of a PDF is on, counted from zero. */
internal fun pdfSpokenPageIndex(locator: Locator?): Int? =
    locator?.locations?.position?.minus(1)?.takeIf { it >= 0 }

/**
 * Read aloud for the PDF reader. It runs a session of the same service that reads EPUBs aloud,
 * with the same controls, voices and settings, and tells the reader which page is being spoken so
 * it can turn to it, and where on that page the sentence being spoken is so it can mark it.
 */
@OptIn(ExperimentalReadiumApi::class)
internal class PdfReadAloudController(
    private val activity: FragmentActivity,
    private val ownerToken: String,
    private val readerKey: String,
    private val libraryId: String,
    private val fileId: String?,
    private val filePath: String,
    private val title: () -> String,
    /** The reader's locator for the page on screen, which is where reading aloud starts. */
    private val currentPageLocator: () -> Locator?,
    /** Speech has moved to this page. */
    private val onPageSpoken: (pageIndex: Int) -> Unit,
    /** The sentence being spoken moved: where it is drawn, or null for nothing to mark. */
    private val onHighlightChanged: (PdfSpokenHighlight?) -> Unit,
    /** The controls appeared or went, so the reader can make or take back room for them. */
    private val onControlsVisibilityChanged: () -> Unit,
    /** Speech started or stopped while the reader was off screen. */
    private val onBackgroundPlaybackChanged: (playing: Boolean) -> Unit
) {
    private val appContext = activity.applicationContext
    private val preferencesStore = AppPreferencesStore(activity)

    var controlsVisible by mutableStateOf(false)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var canGoPrevious by mutableStateOf(false)
        private set
    var canGoNext by mutableStateOf(false)
        private set
    var settings by mutableStateOf(preferencesStore.readEpubTtsSettings())
        private set
    var voiceLanguageTag by mutableStateOf<String?>(null)
        private set
    var voices by mutableStateOf<List<EpubTtsVoice>>(emptyList())
        private set

    private var binder: EpubTtsPlaybackService.PlaybackBinder? = null
    private var connection: EpubTtsServiceConnection? = null
    private var stateJob: Job? = null
    private var pendingSpec: EpubTtsSessionSpec? = null
    private var startRequestId: Long? = null
    private var lastFailureSerial = 0L
    private var lastVoiceCompatibilityWarningSerial = 0L
    private var lastSpokenPage = -1
    private var highlight: PdfSpokenHighlight? = null

    /** A session for this reader is being prepared or is running, playing or paused. */
    val hasSession: Boolean
        get() = binder?.state?.value?.let { state ->
            state.ownerToken == ownerToken && state.readerKey == readerKey && state.hasSession
        } == true

    /** Connects to the service, and picks up a session this reader had before it was recreated. */
    fun bind() {
        if (connection != null) return
        connection = EpubTtsServiceConnection(
            context = appContext,
            onConnected = { service ->
                binder = service
                observe(service)
                openPendingSession()
            },
            onDisconnected = {
                binder = null
                stateJob?.cancel()
                stateJob = null
            }
        ).also(EpubTtsServiceConnection::bind)
    }

    /** [readerIsClosing] ends the session; a reader that is only being recreated keeps it. */
    fun release(readerIsClosing: Boolean) {
        if (readerIsClosing) close()
        stateJob?.cancel()
        stateJob = null
        connection?.unbind()
        connection = null
        binder = null
    }

    /** A voice warning that arrived while the reader was off screen is shown once it is back. */
    fun onReaderResumed() {
        binder?.state?.value?.let(::maybeWarnAboutVoiceCompatibility)
    }

    /** Starts reading aloud from the page on screen, after the notice about network voices. */
    fun request() {
        val privacy = activity.getSharedPreferences(
            ReadiumEpubReaderActivity.TTS_PRIVACY_PREFERENCES,
            Context.MODE_PRIVATE
        )
        if (privacy.getBoolean(ReadiumEpubReaderActivity.TTS_PRIVACY_ACKNOWLEDGED, false)) {
            start()
            return
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.tts_privacy_title)
            .setMessage(R.string.tts_privacy_message)
            .setPositiveButton(R.string.common_continue) { _, _ ->
                privacy.edit {
                    putBoolean(ReadiumEpubReaderActivity.TTS_PRIVACY_ACKNOWLEDGED, true)
                }
                start()
            }
            .setNegativeButton(R.string.common_cancel, null)
            .show()
    }

    fun togglePlayback() {
        val service = binder ?: return
        if (isPlaying) service.pause(ownerToken) else service.play(ownerToken)
    }

    fun previous() {
        binder?.previous(ownerToken)
    }

    fun next() {
        binder?.next(ownerToken)
    }

    fun applySettings(value: EpubTtsSettings) {
        val normalized = value.normalized()
        settings = normalized
        preferencesStore.saveEpubTtsSettings(normalized)
        binder?.setSettings(normalized, ownerToken)
    }

    fun close() {
        cancelPendingStart()
        binder?.stop(ownerToken)
        EpubTtsModuleImpl.stop(appContext, ownerToken)
        showStopped()
    }

    private fun start(playWhenReady: Boolean = true) {
        val initialLocator = currentPageLocator()
        if (initialLocator == null || !File(filePath).isFile ||
            activity.isFinishing || activity.isDestroyed
        ) {
            Toast.makeText(activity, R.string.pdf_tts_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        (activity.application as BookOrbitApplication).audioPlaybackController.pause()
        cancelPendingStart()
        EpubTtsModuleImpl.stop(appContext, ownerToken)
        val accountEpoch = EpubTtsModuleImpl.currentAccountEpoch()
        val requestId = EpubTtsModuleImpl.beginRequest()
        startRequestId = requestId
        EpubTtsModuleImpl.start(
            appContext,
            ownerToken = ownerToken,
            requestId = requestId,
            accountEpoch = accountEpoch,
            readerKey = readerKey,
            title = title()
        )
        connection?.bind()
        pendingSpec = EpubTtsSessionSpec(
            ownerToken = ownerToken,
            requestId = requestId,
            accountEpoch = accountEpoch,
            readerKey = readerKey,
            libraryId = libraryId,
            bookId = null,
            fileId = fileId,
            filePath = filePath,
            title = title(),
            initialLocator = initialLocator,
            settings = settings,
            playWhenReady = playWhenReady,
            mediaKind = MediaKind.PDF
        )
        lastSpokenPage = -1
        showControls()
        openPendingSession()
    }

    private fun openPendingSession() {
        val service = binder ?: return
        val spec = pendingSpec ?: return
        pendingSpec = null
        if (!service.open(spec) && startRequestId == spec.requestId) startRequestId = null
    }

    private fun cancelPendingStart() {
        val requestId = startRequestId
        pendingSpec = null
        startRequestId = null
        requestId?.let(EpubTtsModuleImpl::cancelRequest)
    }

    private fun observe(service: EpubTtsPlaybackService.PlaybackBinder) {
        stateJob?.cancel()
        stateJob = activity.lifecycleScope.launch {
            service.state.collect { state ->
                if (state.ownerToken != ownerToken) {
                    showStopped()
                    return@collect
                }
                maybeWarnAboutVoiceCompatibility(state)
                if (state.failure != null && state.failureSerial > lastFailureSerial) {
                    lastFailureSerial = state.failureSerial
                    showFailure(state.failure)
                    return@collect
                }
                if (state.readerKey != readerKey || !state.hasSession) {
                    showStopped()
                    return@collect
                }
                val wasPlaying = isPlaying
                settings = state.settings.normalized()
                voiceLanguageTag = state.voiceLanguageTag
                voices = state.voices
                isPlaying = state.isPlaying
                canGoPrevious = state.canGoPrevious
                canGoNext = state.canGoNext
                showControls()
                notifyBackgroundPlayback(wasPlaying)
                pdfSpokenPageIndex(state.locator)?.takeIf { it != lastSpokenPage }?.let { page ->
                    lastSpokenPage = page
                    onPageSpoken(page)
                }
                showHighlight(state.pdfHighlight)
            }
        }
    }

    private fun showHighlight(value: PdfSpokenHighlight?) {
        if (value == highlight) return
        highlight = value
        onHighlightChanged(value)
    }

    private fun showControls() {
        if (controlsVisible) return
        controlsVisible = true
        onControlsVisibilityChanged()
    }

    private fun showStopped() {
        val wasPlaying = isPlaying
        isPlaying = false
        canGoPrevious = false
        canGoNext = false
        voiceLanguageTag = null
        voices = emptyList()
        showHighlight(null)
        notifyBackgroundPlayback(wasPlaying)
        if (controlsVisible) {
            controlsVisible = false
            onControlsVisibilityChanged()
        }
    }

    private fun notifyBackgroundPlayback(wasPlaying: Boolean) {
        if (isPlaying == wasPlaying) return
        if (activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        onBackgroundPlaybackChanged(isPlaying)
    }

    private fun maybeWarnAboutVoiceCompatibility(state: EpubTtsServiceState) {
        if (!state.voiceCompatibilityConfirmationRequired ||
            state.isPreparing || state.failure != null ||
            state.voiceCompatibilityWarningSerial <= lastVoiceCompatibilityWarningSerial ||
            !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            activity.isFinishing
        ) return
        lastVoiceCompatibilityWarningSerial = state.voiceCompatibilityWarningSerial
        AlertDialog.Builder(activity)
            .setTitle(R.string.tts_voice_compatibility_title)
            .setMessage(R.string.tts_voice_compatibility_message)
            .setPositiveButton(R.string.common_continue) { _, _ ->
                binder?.confirmVoiceCompatibility(ownerToken)
            }
            .setNegativeButton(R.string.common_cancel) { _, _ -> close() }
            .setOnCancelListener { close() }
            .show()
    }

    private fun showFailure(failure: EpubTtsFailureKind) {
        val failedLanguageTag = voiceLanguageTag
        val failedVoiceId = failedLanguageTag?.let(settings.voiceIds::get)
        close()
        if (activity.isFinishing || activity.isDestroyed) return
        when {
            failure == EpubTtsFailureKind.NO_TEXT ->
                Toast.makeText(activity, R.string.pdf_tts_no_text, Toast.LENGTH_LONG).show()
            failure == EpubTtsFailureKind.LANGUAGE_DATA ->
                AlertDialog.Builder(activity)
                    .setTitle(R.string.tts_voice_data_missing_title)
                    .setMessage(R.string.tts_voice_data_missing_message)
                    .setPositiveButton(R.string.tts_install_voice) { _, _ ->
                        AndroidTtsEngine.requestInstallVoice(appContext)
                    }
                    .setNegativeButton(R.string.common_cancel, null)
                    .show()
            failedLanguageTag != null && failedVoiceId != null -> {
                // A voice chosen by hand is the likeliest cause: go back to Android's own voice
                // and wait, paused, for the reader to try again.
                applySettings(settings.copy(voiceIds = settings.voiceIds - failedLanguageTag))
                start(playWhenReady = false)
                AlertDialog.Builder(activity)
                    .setTitle(R.string.tts_voice_failed_title)
                    .setMessage(R.string.tts_voice_failed_default_message)
                    .setPositiveButton(R.string.epub_ok, null)
                    .show()
            }
            else -> Toast.makeText(
                activity,
                if (failure == EpubTtsFailureKind.NETWORK) {
                    R.string.tts_voice_failed_network
                } else {
                    R.string.tts_voice_failed_generic
                },
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
