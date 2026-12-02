package com.vangeaux.lagrange.provider.opds

import android.content.Context
import com.vangeaux.lagrange.BookReadStatus
import com.vangeaux.lagrange.BookSummary
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

internal data class OpdsLocalReadingProgress(
    val position: Long,
    val pageIndex: Int,
    val percent: Float?,
    val lastReadAtMillis: Long
)

internal fun applyOpdsLocalReadingProgress(
    book: BookSummary,
    progress: OpdsLocalReadingProgress
): BookSummary {
    val percent = progress.percent?.takeIf(Float::isFinite)?.coerceIn(0f, 100f)
    val hasStarted = progress.position > 0L || progress.pageIndex > 0 || (percent ?: 0f) > 0f
    val isComplete = percent != null && percent >= 99.5f
    val status = when {
        isComplete -> BookReadStatus.READ
        hasStarted -> BookReadStatus.READING
        else -> BookReadStatus.UNREAD
    }
    return book.copy(
        progressPositionMs = progress.position.coerceAtLeast(0L),
        progressPageIndex = progress.pageIndex.coerceAtLeast(0),
        progressPercent = percent,
        readerPageIndex = progress.pageIndex.coerceAtLeast(0),
        readStatus = status,
        isRead = isComplete,
        lastReadAtMillis = progress.lastReadAtMillis
    )
}

internal fun opdsLocalReadingProgressBookKey(book: BookSummary): String =
    sha256("${book.id}\u0000${book.fileId.orEmpty()}")

internal class OpdsLocalReadingProgressStore(filesDir: File) {
    constructor(context: Context) : this(context.filesDir)

    private val file = File(filesDir, "opds_local_reading_progress.json")

    suspend fun write(storageScopeId: String, book: BookSummary, progress: OpdsLocalReadingProgress) = mutex.withLock {
        require(storageScopeId.isNotBlank())
        val all = readAllStored().toMutableList()
        val scopeKey = sha256(storageScopeId)
        val bookKey = opdsLocalReadingProgressBookKey(book)
        val index = all.indexOfFirst { it.scopeKey == scopeKey && it.bookKey == bookKey }
        val normalized = progress.copy(
            position = progress.position.coerceAtLeast(0L),
            pageIndex = progress.pageIndex.coerceAtLeast(0),
            percent = progress.percent?.takeIf(Float::isFinite)?.coerceIn(0f, 100f),
            lastReadAtMillis = progress.lastReadAtMillis.coerceAtLeast(0L)
        )
        val existing = all.getOrNull(index)
        if (existing == null || normalized.lastReadAtMillis >= existing.progress.lastReadAtMillis) {
            val entry = StoredProgress(scopeKey, bookKey, normalized)
            if (index >= 0) all[index] = entry else all += entry
            writeAll(all)
        }
    }

    suspend fun read(storageScopeId: String, book: BookSummary): OpdsLocalReadingProgress? = mutex.withLock {
        readAllStored().firstOrNull {
            it.scopeKey == sha256(storageScopeId) && it.bookKey == opdsLocalReadingProgressBookKey(book)
        }?.progress
    }

    suspend fun readAll(storageScopeId: String): Map<String, OpdsLocalReadingProgress> = mutex.withLock {
        val scopeKey = sha256(storageScopeId)
        readAllStored().asSequence()
            .filter { it.scopeKey == scopeKey }
            .associate { it.bookKey to it.progress }
    }

    private fun readAllStored(): List<StoredProgress> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (index in 0 until array.length()) {
                    runCatching {
                        val item = array.getJSONObject(index)
                        val percent = if (item.isNull("percent")) null else {
                            item.getDouble("percent").toFloat().takeIf(Float::isFinite)?.coerceIn(0f, 100f)
                        }
                        add(
                            StoredProgress(
                                scopeKey = item.getString("scopeKey"),
                                bookKey = item.getString("bookKey"),
                                progress = OpdsLocalReadingProgress(
                                    position = item.getLong("position").coerceAtLeast(0L),
                                    pageIndex = item.getInt("pageIndex").coerceAtLeast(0),
                                    percent = percent,
                                    lastReadAtMillis = item.getLong("lastReadAtMillis").coerceAtLeast(0L)
                                )
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeAll(entries: List<StoredProgress>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(JSONObject().apply {
                put("scopeKey", entry.scopeKey)
                put("bookKey", entry.bookKey)
                put("position", entry.progress.position)
                put("pageIndex", entry.progress.pageIndex)
                put("percent", entry.progress.percent ?: JSONObject.NULL)
                put("lastReadAtMillis", entry.progress.lastReadAtMillis)
            })
        }
        val directory = requireNotNull(file.parentFile)
        Files.createDirectories(directory.toPath())
        val temporary = Files.createTempFile(directory.toPath(), "opds-reading-progress-", ".tmp")
        try {
            Files.write(temporary, array.toString().toByteArray(Charsets.UTF_8))
            try {
                Files.move(temporary, file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private data class StoredProgress(
        val scopeKey: String,
        val bookKey: String,
        val progress: OpdsLocalReadingProgress
    )

    private companion object {
        val mutex = Mutex()
    }
}

private fun sha256(value: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    val digits = "0123456789abcdef"
    return buildString(bytes.size * 2) {
        bytes.forEach { byte ->
            val unsigned = byte.toInt() and 0xff
            append(digits[unsigned ushr 4])
            append(digits[unsigned and 0x0f])
        }
    }
}
