package com.vangeaux.lagrange

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

internal fun shouldUseReadiumEpubReader(mediaKind: MediaKind): Boolean =
    mediaKind == MediaKind.EPUB

internal fun dispatchReadiumEpubReaderResult(
    progress: ReadiumEpubProgressResult?,
    volumeDirection: EpubSeriesVolumeDirection?,
    reason: ReaderCompletionReason,
    onProgress: (ReadiumEpubProgressResult) -> Unit,
    onAdjacentVolume: (EpubSeriesVolumeDirection) -> Unit,
    onFinished: () -> Unit
) {
    progress?.let(onProgress)
    if (volumeDirection != null) {
        onAdjacentVolume(volumeDirection)
        return
    }
    if (shouldCloseReader(reason)) onFinished()
}

@Composable
internal fun ReadiumEpubReaderLauncher(
    source: EpubReaderSource,
    fileId: String? = null,
    bookId: String? = null,
    title: String,
    author: String? = null,
    coverUrl: String? = null,
    readerKey: String,
    publicationFingerprint: String?,
    persistenceScope: EpubReaderScope? = null,
    libraryId: String,
    launchMode: ReaderLaunchMode,
    initialChapter: Int,
    initialPage: Int,
    initialPageCount: Int = 1,
    initialPercent: Float? = null,
    serverProgressPercent: Float? = null,
    lastReportedProgressPercent: Float? = null,
    initialLocatorJson: String? = null,
    initialCfi: String? = null,
    initialAnnotationText: String? = null,
    initialAnnotationChapterIndex: Int? = null,
    initialAnnotationId: String? = null,
    initialAnnotationColor: String? = null,
    initialAnnotationStyle: String? = null,
    hasPreviousSeriesVolume: Boolean = false,
    hasNextSeriesVolume: Boolean = false,
    openAtPublicationEnd: Boolean = false,
    onAdjacentVolume: (EpubSeriesVolumeDirection) -> Unit = {},
    onProgress: (chapterIndex: Int, pageIndex: Int, pageCount: Int, percent: Float?, locatorJson: String?) -> Unit,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val latestOnFinished by rememberUpdatedState(onFinished)
    val latestOnProgress by rememberUpdatedState(onProgress)
    val latestOnAdjacentVolume by rememberUpdatedState(onAdjacentVolume)
    var launchState by rememberSaveable(stateSaver = ReaderLaunchStateSaver) {
        mutableStateOf(ReaderLaunchState())
    }
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val progress = ReadiumEpubReaderActivity.readProgressResult(result.data)
        progress?.let {
            ProgressSyncDiagnostics.log(
                "launcher_result percent=${it.percent ?: "missing"} " +
                    "locator_cfi_present=${epubBookmarkCfiFromLocatorJson(it.locatorJson.orEmpty()) != null}"
            )
        }
        dispatchReadiumEpubReaderResult(
            progress = progress,
            volumeDirection = ReadiumEpubReaderActivity.readSeriesVolumeHandoffDirection(result.data),
            reason = readerCompletionReason(result.data?.getStringExtra(EXTRA_READER_COMPLETION_REASON)),
            onProgress = { update ->
                latestOnProgress(
                    update.chapterIndex,
                    update.pageIndex,
                    update.pageCount,
                    update.percent,
                    update.locatorJson
                )
            },
            onAdjacentVolume = latestOnAdjacentVolume,
            onFinished = latestOnFinished
        )
    }
    LaunchedEffect(source, title, readerKey, libraryId, launchMode) {
        val sourceIdentity = when (source) {
            is EpubReaderSource.Local -> source.file.absolutePath
            is EpubReaderSource.Remote -> remoteEpubPublicationFingerprint(source.url)
        }
        val token = listOf(sourceIdentity, readerKey, launchMode.name).joinToString("|")
        val claim = claimReaderLaunch(launchState, token)
        if (claim.shouldLaunch) {
            launchState = claim.state
            launcher.launch(
                ReadiumEpubReaderActivity.createIntent(
                    context = context,
                    file = (source as? EpubReaderSource.Local)?.file,
                    remotePublicationUrl = (source as? EpubReaderSource.Remote)?.url,
                    fileId = fileId,
                    bookId = bookId,
                    title = title,
                    author = author,
                    coverUrl = coverUrl,
                    readerKey = readerKey,
                    publicationFingerprint = publicationFingerprint,
                    persistenceScope = persistenceScope,
                    libraryId = libraryId,
                    launchMode = launchMode,
                    initialChapter = initialChapter,
                    initialPage = initialPage,
                    initialPageCount = initialPageCount,
                    initialPercent = initialPercent,
                    serverProgressPercent = serverProgressPercent,
                    lastReportedProgressPercent = lastReportedProgressPercent,
                    initialLocatorJson = initialLocatorJson,
                    initialCfi = initialCfi,
                    initialAnnotationText = initialAnnotationText,
                    initialAnnotationChapterIndex = initialAnnotationChapterIndex,
                    initialAnnotationId = initialAnnotationId,
                    initialAnnotationColor = initialAnnotationColor,
                    initialAnnotationStyle = initialAnnotationStyle,
                    hasPreviousSeriesVolume = hasPreviousSeriesVolume,
                    hasNextSeriesVolume = hasNextSeriesVolume,
                    openAtPublicationEnd = openAtPublicationEnd
                )
            )
        }
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}
