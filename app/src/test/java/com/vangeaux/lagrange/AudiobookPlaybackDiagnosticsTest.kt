package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiobookPlaybackDiagnosticsTest {
    @Test
    fun enabledOnlyForDebugAndPerfR8BuildTypes() {
        assertTrue(AudiobookPlaybackDiagnostics.isEnabled("debug"))
        assertTrue(AudiobookPlaybackDiagnostics.isEnabled("perfR8"))
        assertFalse(AudiobookPlaybackDiagnostics.isEnabled("release"))
        assertFalse(AudiobookPlaybackDiagnostics.isEnabled("perfControl"))
    }

    @Test
    fun formatSanitizesValuesAndNeverEmitsForbiddenIdentifiers() {
        val line = AudiobookPlaybackDiagnostics.formatLine(
            wallMs = 1_700_000_000_000L,
            monotonicMs = 42L,
            sessionGeneration = 7L,
            event = "player_state",
            fields = mapOf(
                "state" to "ready\nurl=https://example.invalid/book/123",
                "errorClass" to "java.lang.IllegalStateException: secret title",
                "fileId" to "file-123"
            )
        )
        assertTrue(line.startsWith("{\"wallMs\":1700000000000,\"monoMs\":42,\"sessionGeneration\":7,\"event\":\"player_state\""))
        assertTrue(line.contains("ready_url_https_example.invalid_book_123"))
        assertTrue(line.contains("java.lang.IllegalStateException_secret_title"))
        assertFalse(line.contains("file-123"))
        assertFalse(line.contains("https://"))
    }

    @Test
    fun boundedRotationKeepsAtMostConfiguredFilesAndBytes() {
        val policy = AudiobookPlaybackDiagnostics.RetentionPolicy(maxFiles = 4, maxBytes = 2 * 1024 * 1024)
        assertEquals(4, policy.maxFiles)
        assertEquals(2 * 1024 * 1024, policy.maxBytes)
        assertTrue(policy.shouldRotate(2 * 1024 * 1024L))
        assertFalse(policy.shouldRotate(2 * 1024 * 1024L - 1L))
    }
}
