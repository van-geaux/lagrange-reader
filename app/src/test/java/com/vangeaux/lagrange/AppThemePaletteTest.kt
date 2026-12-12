package com.vangeaux.lagrange

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AppThemePaletteTest {
    @Test
    fun `follow system uses light or charcoal while explicit choices ignore system state`() {
        assertEquals(
            appColorSchemeForTheme(AppThemeMode.LIGHT, systemDark = false),
            appColorSchemeForTheme(AppThemeMode.FOLLOW_SYSTEM, systemDark = false)
        )
        assertEquals(
            appColorSchemeForTheme(AppThemeMode.CHARCOAL, systemDark = false),
            appColorSchemeForTheme(AppThemeMode.FOLLOW_SYSTEM, systemDark = true)
        )
        assertEquals(
            appColorSchemeForTheme(AppThemeMode.OLED_BLACK, systemDark = false),
            appColorSchemeForTheme(AppThemeMode.OLED_BLACK, systemDark = true)
        )
        assertEquals(
            appColorSchemeForTheme(AppThemeMode.COLOR_EINK, systemDark = false),
            appColorSchemeForTheme(AppThemeMode.COLOR_EINK, systemDark = true)
        )
    }

    @Test
    fun `dark choices expose distinct neutral warm and oled backgrounds`() {
        val charcoal = appColorSchemeForTheme(AppThemeMode.CHARCOAL, systemDark = false)
        val warmBlack = appColorSchemeForTheme(AppThemeMode.WARM_BLACK, systemDark = false)
        val oledBlack = appColorSchemeForTheme(AppThemeMode.OLED_BLACK, systemDark = false)

        assertEquals(Color(0xFF0D0F12), charcoal.background)
        assertEquals(Color(0xFF100E0B), warmBlack.background)
        assertEquals(Color.Black, oledBlack.background)
        assertNotEquals(charcoal.surface, warmBlack.surface)
        assertNotEquals(warmBlack.surface, oledBlack.surface)
        assertNotEquals(oledBlack.background, oledBlack.surface)
    }

    @Test
    fun `colour eink palette uses opaque white surfaces and strong boundaries`() {
        val colorEink = appColorSchemeForTheme(AppThemeMode.COLOR_EINK, systemDark = true)

        assertEquals(Color.White, colorEink.background)
        assertEquals(Color.White, colorEink.surface)
        assertEquals(Color.Black, colorEink.onBackground)
        assertEquals(Color.Black, colorEink.onSurface)
        assertEquals(Color.Black, colorEink.outline)
        assertEquals(Color(0xFFDADADA), colorEink.surfaceContainerHigh)
        assertEquals(Color(0xFF003F8F), colorEink.primary)
        assertEquals(Color.White, colorEink.onPrimary)
        assertEquals(Color.Transparent, colorEink.surfaceTint)
    }

    @Test
    fun `browsing themes use neutral layered surfaces without flattening oled or eink`() {
        val light = appColorSchemeForTheme(AppThemeMode.LIGHT, systemDark = false)
        val charcoal = appColorSchemeForTheme(AppThemeMode.CHARCOAL, systemDark = false)
        val warmBlack = appColorSchemeForTheme(AppThemeMode.WARM_BLACK, systemDark = false)
        val oledBlack = appColorSchemeForTheme(AppThemeMode.OLED_BLACK, systemDark = false)
        val colorEink = appColorSchemeForTheme(AppThemeMode.COLOR_EINK, systemDark = false)

        assertEquals(Color(0xFFF8F7F4), light.background)
        assertEquals(Color.White, light.surface)
        assertEquals(Color(0xFFF0F1F2), light.surfaceContainerLow)
        assertEquals(Color(0xFF0D0F12), charcoal.background)
        assertEquals(Color(0xFF15181C), charcoal.surface)
        assertEquals(Color(0xFF191D22), charcoal.surfaceContainerLow)
        assertEquals(Color(0xFF252B32), charcoal.surfaceContainerHigh)
        assertEquals(Color(0xFF100E0B), warmBlack.background)
        assertEquals(Color(0xFF211C17), warmBlack.surfaceContainerLow)
        assertEquals(Color.Black, oledBlack.background)
        assertEquals(Color(0xFF101010), oledBlack.surface)
        assertEquals(Color.White, colorEink.background)
        assertEquals(Color.White, colorEink.surface)
    }

    @Test
    fun `screen and section headings use sans serif hierarchy`() {
        assertEquals(FontFamily.SansSerif, OrbitTypography.headlineSmall.fontFamily)
        assertEquals(FontFamily.SansSerif, OrbitTypography.titleLarge.fontFamily)
    }
}
