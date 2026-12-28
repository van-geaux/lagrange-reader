package com.vangeaux.lagrange

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import org.junit.Assert.assertEquals
import org.junit.Test

class AudiobookFullPlayerThemeTest {

    @Test
    fun `lock icon depicts the current locked state`() {
        assertEquals(Icons.Default.Lock, fullPlayerLockIcon(playerLocked = true))
        assertEquals(Icons.Default.LockOpen, fullPlayerLockIcon(playerLocked = false))
    }

    @Test
    fun `locked player disables both available seeks and unavailable chapter stays disabled`() {
        assertEquals(false, fullPlayerSeekEnabled(playerLocked = true, seekAvailable = true))
        assertEquals(false, fullPlayerSeekEnabled(playerLocked = false, seekAvailable = false))
        assertEquals(true, fullPlayerSeekEnabled(playerLocked = false, seekAvailable = true))
        assertEquals(false, fullPlayerActionEnabled(playerLocked = true))
        assertEquals(false, fullPlayerActionEnabled(playerLocked = true, actionAvailable = false))
        assertEquals(false, fullPlayerActionEnabled(playerLocked = false, actionAvailable = false))
        assertEquals(true, fullPlayerActionEnabled(playerLocked = false))
    }

    @Test
    fun fullPlayerProgressLabelsUseWholePercentages() {
        assertEquals("Book progress · 42%", formatFullPlayerProgressLabel("Book progress", 42.4f))
        assertEquals("Chapter progress · 100%", formatFullPlayerProgressLabel("Chapter progress", 125f))
        assertEquals("Chapter progress", formatFullPlayerProgressLabel("Chapter progress", null))
    }
    @Test
    fun `full player palette follows the selected app color scheme`() {
        val lightScheme = appColorSchemeForTheme(AppThemeMode.LIGHT, systemDark = false)
        val darkScheme = appColorSchemeForTheme(AppThemeMode.CHARCOAL, systemDark = false)

        assertEquals(
            FullPlayerPalette(
                background = lightScheme.background,
                content = lightScheme.onBackground,
                secondaryContent = lightScheme.onSurfaceVariant,
                inactiveTrack = lightScheme.onSurfaceVariant.copy(alpha = 0.42f)
            ),
            fullPlayerPalette(lightScheme)
        )
        assertEquals(lightScheme.background, fullPlayerPalette(lightScheme).background)
        assertEquals(darkScheme.background, fullPlayerPalette(darkScheme).background)
        assertEquals(lightScheme.onBackground, fullPlayerPalette(lightScheme).content)
        assertEquals(darkScheme.onBackground, fullPlayerPalette(darkScheme).content)
    }
}
