package com.vangeaux.lagrange.provider.audiobookshelf

import android.content.Context
import com.vangeaux.lagrange.*
import com.vangeaux.lagrange.core.AuthenticatedMediaModule
import com.vangeaux.lagrange.core.DownloadModule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

internal fun audiobookshelfDownloadFilesForBook(book: BookSummary): List<BookSummary> = listOf(book)

internal fun audiobookshelfDownloadEndpoint(base: String, bookId: String, fileId: String?, mediaKind: MediaKind): String {
    val root = base.toHttpUrlOrNull()
        ?: throw UserFacingException("Enter a valid Audiobookshelf server URL.")
    val path = when (mediaKind) {
        MediaKind.AUDIO -> "/api/items/$bookId/file/${requireNotNull(fileId) { "Audiobookshelf audio file identity is unavailable." }}"
        MediaKind.EPUB, MediaKind.PDF -> "/api/items/$bookId/ebook" + fileId?.let { "/$it" }.orEmpty()
        else -> throw UserFacingException("Audiobookshelf cannot download this media type.")
    }
    return root.newBuilder().addPathSegments(path.trimStart('/')).build().toString()
}

internal fun requireAudiobookshelfDownloadSuccess(response: Response) {
    if (response.isSuccessful) return
    if (response.code == 401 || response.code == 403) throw AuthenticationRequiredException()
    throw HttpRequestException(response.code, "download an Audiobookshelf file")
}

internal class AudiobookshelfDownloadTransport(
    private val client: OkHttpClient,
    private val authenticatedMedia: AuthenticatedMediaModule
) {
    suspend fun prepare(base: String, book: BookSummary): Request {
        val url = audiobookshelfDownloadEndpoint(base, book.id, book.fileId, book.mediaKind)
        return Request.Builder()
            .url(url)
            .apply { authenticatedMedia.requestHeaders(url).forEach { (name, value) -> header(name, value) } }
            .get()
            .build()
    }

    fun execute(request: Request): Response = client.newCall(request).execute()

    fun openBlocking(base: String, book: BookSummary): Response = runBlocking { open(base, book) }

    suspend fun open(base: String, book: BookSummary): Response = withContext(Dispatchers.IO) {
        var response = execute(prepare(base, book))
        if (response.code == 401 && authenticatedMedia.recoverAuthentication()) {
            response.close()
            response = execute(prepare(base, book))
        }
        response
    }
}

/** Audiobookshelf-native streaming downloads; bytes are never buffered as a whole in memory. */
internal class AudiobookshelfDownloadModule(
    context: Context,
    private val repository: AudiobookshelfRepository
) : DownloadModule {
    private val appContext = context.applicationContext
    private val downloadStore = DownloadStore(appContext)
    private val auth = repository.authModule
    private val transport = AudiobookshelfDownloadTransport(OkHttpClient(), auth)

    override val handlesDownloadsDirectly: Boolean = true

    override suspend fun downloadBook(
        book: BookSummary,
        storageScopeId: String?,
        onProgress: (Float?) -> Unit
    ): DownloadedBookFile = withContext(Dispatchers.IO) {
        val base = normalizeServerUrl(repository.getServerUrl().orEmpty())
            ?: throw UserFacingException("Enter a valid Audiobookshelf server URL.")
        val fileId = book.fileId ?: book.id
        val profileId = ServerProfileStore(appContext).activeId().orEmpty()
        val currentScope = downloadStorageScopeId(appContext, base, profileId)
            ?: throw AuthenticationRequiredException()
        val capturedScope = storageScopeId ?: currentScope
        if (capturedScope != currentScope) throw AuthenticationRequiredException()
        fun requireCapturedScope() {
            if (downloadStorageScopeId(appContext, base, profileId) != capturedScope) {
                throw AuthenticationRequiredException()
            }
        }

        val existing = downloadStore.find(base, fileId, capturedScope)
        val attempt = downloadStore.findAttempt(base, fileId, capturedScope)
        val origin = attempt?.origin ?: DownloadOrigin.MANUAL
        val policy = AutomaticDownloadPolicyStore(appContext)
            .read(profileId.ifBlank { serverProfileId(base) }, base, capturedScope)

        if (DownloadStorageSelectionStore(appContext).read().usesPortableFolder) {
            return@withContext downloadBookToPortableStorage(
                context = appContext,
                downloadStore = downloadStore,
                serverUrl = base,
                profileId = profileId,
                storageScopeId = capturedScope,
                book = book,
                scheduledAttempt = attempt,
                existingRecord = existing,
                storagePolicy = policy,
                requireCapturedAccountScope = ::requireCapturedScope,
                onProgress = onProgress
            ) { consume ->
                requireCapturedScope()
                transport.openBlocking(base, book).use { response ->
                    requireAudiobookshelfDownloadSuccess(response)
                    val body = response.body ?: throw UserFacingException("Audiobookshelf returned an empty book file.")
                    body.byteStream().use { input -> consume(input, body.contentLength().takeIf { it >= 0L }) }
                }
            }
        }

        reusableDownloadedBook(appContext, book, existing)?.let { reusable ->
            downloadStore.removeAttemptIfOwned(base, fileId, attempt?.requestId.orEmpty(), storageScopeId = capturedScope)
            requireCapturedScope()
            onProgress(1f)
            return@withContext reusable
        }

        val target = downloadStore.ownedTargetOrIsolated(
            serverUrl = base,
            fileId = fileId,
            title = book.title,
            mediaKind = book.mediaKind,
            formatHint = book.format,
            recordedPath = existing?.localPath,
            storageScopeId = capturedScope
        )
        val hadUsableExisting = existing != null && downloadedLocatorPassesIntegrity(appContext, book, existing.localPath)
        if (attempt == null) {
            downloadStore.saveAttemptIfAbsent(
                DownloadAttempt(
                    serverUrl = base,
                    requestId = "",
                    profileId = profileId,
                    storageScopeId = capturedScope,
                    fileId = fileId,
                    bookId = book.id,
                    libraryId = book.libraryId,
                    title = book.title,
                    filename = book.filename,
                    targetPath = target.absolutePath,
                    existingLocalPath = existing?.localPath.takeIf { hadUsableExisting },
                    mediaKind = book.mediaKind,
                    mimeType = book.format,
                    sourceUpdatedAtMillis = book.updatedAtMillis,
                    origin = DownloadOrigin.MANUAL,
                    requiresQueueOwnership = false
                )
            )
        }

        target.parentFile?.mkdirs()
        val stageId = attempt?.requestId?.takeIf(String::isNotBlank) ?: UUID.randomUUID().toString()
        val temporary = File(target.parentFile, ".${target.name}.part.$stageId")
        val reservationId = "$base\u0000$fileId\u0000$stageId"
        var retainStage = false
        if (!downloadStore.markAttemptStateIfOwned(
                base, fileId, attempt?.requestId.orEmpty(), DownloadAttemptState.STAGING,
                temporary, capturedScope
            )
        ) throw CancellationException("This download was replaced by a newer request.")
        if (temporary.exists() && !temporary.delete()) {
            throw UserFacingException("Unable to replace the interrupted Audiobookshelf download stage.")
        }

        try {
            requireCapturedScope()
            transport.open(base, book).use { response ->
                requireAudiobookshelfDownloadSuccess(response)
                val body = response.body ?: throw UserFacingException("Audiobookshelf returned an empty book file.")
                val total = body.contentLength().takeIf { it > 0L }
                if (total != null && downloadIsIndividuallyOverCap(total, origin, policy)) {
                    throw LocalBookStorageLimitException("This file is larger than the maximum local-book storage limit.")
                }
                val (capacity, initialAllowance) = AutomaticDownloadStorage.prepareTransfer(
                    context = appContext,
                    serverUrl = base,
                    profileId = profileId,
                    policy = policy,
                    declaredBytes = total,
                    existingFinalBytes = existing?.let { LocalDownloadAccess(appContext).length(it.localPath) }?.coerceAtLeast(0L) ?: 0L,
                    protectedFileIds = setOf(fileId),
                    allowRemoval = true,
                    reservationId = reservationId,
                    stagedPath = temporary.absolutePath,
                    origin = origin
                )
                if (!capacity.allowed || (total != null && initialAllowance.maximumAdditionalBytes != Long.MAX_VALUE && total > initialAllowance.maximumAdditionalBytes)) {
                    throw LocalBookStorageLimitException(capacity.message ?: "This download would exceed the configured storage limits.")
                }
                onProgress(0f.takeIf { total != null })
                var copied = 0L
                var allowance = initialAllowance
                body.byteStream().use { input ->
                    FileOutputStream(temporary).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            requireCapturedScope()
                            val count = input.read(buffer)
                            if (count < 0) break
                            var permitted = allowance.permitsCurrentPolicyAndReserve(appContext, temporary, copied, count, origin)
                            if (!permitted && total == null) {
                                val (extendedCapacity, extendedAllowance) = AutomaticDownloadStorage.extendUnknownTransfer(
                                    context = appContext,
                                    serverUrl = base,
                                    profileId = profileId,
                                    policy = policy,
                                    bytesWritten = copied,
                                    protectedFileIds = setOf(fileId),
                                    reservationId = reservationId,
                                    stagedPath = temporary.absolutePath
                                )
                                if (extendedCapacity.allowed) allowance = extendedAllowance
                                permitted = extendedCapacity.allowed && allowance.permitsCurrentPolicyAndReserve(
                                    appContext, temporary, copied, count, origin
                                )
                            }
                            if (!permitted) {
                                throw LocalBookStorageLimitException("The download stopped before crossing the configured local-book storage limits.")
                            }
                            output.write(buffer, 0, count)
                            copied += count
                            onProgress(total?.let { (copied.toFloat() / it).coerceIn(0f, 1f) })
                        }
                    }
                }
                if (!temporary.isFile || temporary.length() <= 0L || (total != null && copied != total)) {
                    throw UserFacingException("The downloaded Audiobookshelf file was empty or incomplete.")
                }
                if (!downloadedFilePassesIntegrity(book, temporary)) {
                    val suffix = if (hadUsableExisting) " The previous local copy was kept." else ""
                    throw UserFacingException("The downloaded Audiobookshelf file did not pass integrity checks.$suffix")
                }
            }

            val record = DownloadRecord(
                serverUrl = base,
                profileId = profileId,
                storageScopeId = capturedScope,
                fileId = fileId,
                bookId = book.id,
                libraryId = book.libraryId,
                title = book.title,
                filename = book.filename ?: target.name,
                localPath = target.absolutePath,
                mediaKind = book.mediaKind,
                mimeType = book.format,
                sourceUpdatedAtMillis = book.updatedAtMillis,
                downloadedAtMillis = existing?.downloadedAtMillis ?: System.currentTimeMillis(),
                lastAccessedAtMillis = listOfNotNull(existing?.lastAccessedAtMillis, book.lastReadAtMillis).maxOrNull(),
                lastKnownCompleted = when {
                    book.isRead -> true
                    book.readStatus != null -> book.readStatus.isCompletedStatus()
                    else -> existing?.lastKnownCompleted
                },
                sizeBytes = temporary.length().coerceAtLeast(0L),
                origin = existing?.origin ?: attempt?.origin ?: DownloadOrigin.MANUAL,
                status = DownloadRecordStatus.COMPLETE
            )
            existing?.takeUnless { localDownloadLocatorsMatch(it.localPath, target.absolutePath) }
                ?.let { PortableDownloadCleanup.defer(appContext, it) }
            requireCapturedScope()
            val committed = try {
                verifyAndCommitDownloadWhenReaderInactive(
                    context = appContext,
                    downloadStore = downloadStore,
                    serverUrl = base,
                    storageScopeId = capturedScope,
                    fileId = fileId,
                    requestId = attempt?.requestId.orEmpty(),
                    stagedFile = temporary,
                    targetFile = target,
                    record = record
                )
            } catch (deferred: DownloadReplacementDeferredException) {
                retainStage = true
                throw deferred
            }
            if (!committed) throw CancellationException("This download was replaced by a newer request.")
            onProgress(1f)
        } finally {
            AutomaticDownloadStorage.releaseTransfer(appContext, reservationId)
            if (!retainStage && temporary.exists()) temporary.delete()
        }
        PortableDownloadCleanup.schedule(appContext)
        DownloadedBookFile(target.absolutePath, target)
    }

    override suspend fun loadAudiobookDownloadFiles(book: BookSummary): List<BookSummary> =
        audiobookshelfDownloadFilesForBook(book)

    override suspend fun deleteLocalCopy(book: BookSummary) {
        val base = normalizeServerUrl(repository.getServerUrl().orEmpty()) ?: return
        downloadStore.delete(base, book.fileId ?: book.id)
    }

    override suspend fun deleteLocalCopies(book: BookSummary): Set<String> {
        val fileId = book.fileId ?: book.id
        deleteLocalCopy(book)
        return setOf(fileId)
    }
}
