package com.vangeaux.lagrange

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Opt-in, sanitized diagnostics for issue #379 runtime reproduction. */
internal object AudiobookPlaybackDiagnostics {
    const val TAG = "Issue379Audio"
    private const val MAX_FILES = 4
    private const val MAX_BYTES = 2 * 1024 * 1024L
    private val forbiddenKeys = setOf(
        "title", "artist", "album", "fileId", "bookId", "libraryId", "mediaId", "url", "uri",
        "headers", "credential", "token", "content", "message", "exceptionMessage"
    )

    data class RetentionPolicy(val maxFiles: Int = MAX_FILES, val maxBytes: Long = MAX_BYTES) {
        fun shouldRotate(currentBytes: Long): Boolean = currentBytes >= maxBytes
    }

    fun isEnabled(buildType: String): Boolean = buildType == "debug" || buildType == "perfR8"

    fun formatLine(
        wallMs: Long,
        monotonicMs: Long,
        sessionGeneration: Long,
        event: String,
        fields: Map<String, Any?> = emptyMap()
    ): String {
        val values = linkedMapOf<String, Any?>(
            "wallMs" to wallMs,
            "monoMs" to monotonicMs,
            "sessionGeneration" to sessionGeneration,
            "event" to event
        )
        fields.forEach { (key, value) ->
            if (key !in forbiddenKeys) values[key] = value
        }
        return values.entries.joinToString(prefix = "{", postfix = "}", separator = ",") { (key, value) ->
            "\"${jsonEscape(key)}\":${jsonValue(value)}"
        }
    }

    private fun jsonValue(value: Any?): String = when (value) {
        null -> "null"
        is Boolean, is Number -> value.toString()
        else -> "\"${jsonEscape(sanitizeValue(value.toString()))}\""
    }

    private fun sanitizeValue(value: String): String =
        value.replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_')

    private fun jsonEscape(value: String): String = buildString {
        value.forEach { char ->
            when (char) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n', '\r', '\t' -> append('_')
                else -> if (char.code in 0x20..0x7e) append(char) else append('_')
            }
        }
    }

    class Sink(context: Context) {
        private val enabled = isEnabled(BuildConfig.BUILD_TYPE)
        private val directory = if (enabled) context.getExternalFilesDir("issue379-diagnostics") else null
        private val policy = RetentionPolicy()
        private val lock = Any()

        fun write(sessionGeneration: Long, event: String, fields: Map<String, Any?> = emptyMap()) {
            if (!enabled) return
            val line = formatLine(
                wallMs = System.currentTimeMillis(),
                monotonicMs = SystemClock.elapsedRealtime(),
                sessionGeneration = sessionGeneration,
                event = event,
                fields = fields
            ) + "\n"
            Log.i(TAG, line)
            synchronized(lock) { appendBounded(line) }
        }

        private fun appendBounded(line: String) {
            val dir = directory ?: return
            runCatching {
                dir.mkdirs()
                val active = File(dir, "diagnostics-0.jsonl")
                if (policy.shouldRotate(active.length() + line.toByteArray().size)) rotate(dir)
                active.appendText(line, Charsets.UTF_8)
            }
        }

        private fun rotate(dir: File) {
            for (index in policy.maxFiles - 1 downTo 1) {
                val old = File(dir, "diagnostics-$index.jsonl")
                val next = File(dir, "diagnostics-${index + 1}.jsonl")
                if (old.exists()) {
                    if (index + 1 >= policy.maxFiles) old.delete() else old.renameTo(next)
                }
            }
            File(dir, "diagnostics-0.jsonl").renameTo(File(dir, "diagnostics-1.jsonl"))
        }
    }
}
