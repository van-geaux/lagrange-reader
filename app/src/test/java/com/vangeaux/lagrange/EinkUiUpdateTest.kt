package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EinkUiUpdateTest {
    @Test
    fun `download progress is rounded to the whole percents the UI shows`() {
        assertEquals(0.5f, normalizedDownloadProgress(0.504f)!!, 0f)
        assertEquals(0.5f, normalizedDownloadProgress(0.4951f)!!, 0f)
        assertEquals(0.4f, normalizedDownloadProgress(0.4f)!!, 0f)
        assertEquals(normalizedDownloadProgress(0.501f), normalizedDownloadProgress(0.503f))
        assertNull(normalizedDownloadProgress(null))
    }

    @Test
    fun `download progress is clamped to the bar`() {
        assertEquals(1f, normalizedDownloadProgress(1.7f)!!, 0f)
        assertEquals(0f, normalizedDownloadProgress(-0.2f)!!, 0f)
    }

    @Test
    fun `format label scrolls a few times and never on e-ink or with reduced motion`() {
        assertEquals(FORMAT_LABEL_MARQUEE_ITERATIONS, formatLabelMarqueeIterations(reduceMotion = false, colorEinkTheme = false))
        assertNull(formatLabelMarqueeIterations(reduceMotion = true, colorEinkTheme = false))
        assertNull(formatLabelMarqueeIterations(reduceMotion = false, colorEinkTheme = true))
    }
}
