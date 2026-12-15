package com.vangeaux.lagrange

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.RippleDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val LocalColorEinkTheme = staticCompositionLocalOf { false }

/** Shared gesture contract for every horizontal tab pager in the main app. */
internal object HorizontalTabPagerTokens {
    const val SnapDistancePages = 1
    const val SnapPositionalThreshold = 0.15f
}

/** Main-app page transitions. Primary destinations and nested pages intentionally remain separate. */
internal object PageTransitionTokens {
    object PrimaryNavigation {
        const val DurationMillis = 200
        val Easing = LinearOutSlowInEasing
    }

    object Subpage {
        const val UnderPageTravel = 0.25f
        const val CompactWidthLimitDp = 600
        const val MediumWidthLimitDp = 840
        const val ExpandedWidthLimitDp = 1200
        const val CompactDurationMillis = 260
        const val MediumDurationMillis = 320
        const val ExpandedDurationMillis = 360
        const val WideDurationMillis = 400
        val Easing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
    }
}

internal fun resolveSubpageSlideDurationMillis(windowWidthDp: Int): Int =
    when {
        windowWidthDp < PageTransitionTokens.Subpage.CompactWidthLimitDp ->
            PageTransitionTokens.Subpage.CompactDurationMillis
        windowWidthDp < PageTransitionTokens.Subpage.MediumWidthLimitDp ->
            PageTransitionTokens.Subpage.MediumDurationMillis
        windowWidthDp < PageTransitionTokens.Subpage.ExpandedWidthLimitDp ->
            PageTransitionTokens.Subpage.ExpandedDurationMillis
        else -> PageTransitionTokens.Subpage.WideDurationMillis
    }

internal fun isColorEinkTheme(themeMode: AppThemeMode): Boolean =
    themeMode == AppThemeMode.COLOR_EINK

private val LightColors = lightColorScheme(
    primary = Color(0xFF855400),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDEA3),
    onPrimaryContainer = Color(0xFF2B1A00),
    secondary = Color(0xFF2E6079),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEAF2),
    onSecondaryContainer = Color(0xFF102D3D),
    tertiary = Color(0xFF546575),
    onTertiary = Color.White,
    background = Color(0xFFF8F7F4),
    onBackground = Color(0xFF191B1E),
    surface = Color(0xFFF8F7F4),
    onSurface = Color(0xFF191B1E),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1EFEB),
    surfaceContainer = Color(0xFFEDEBE7),
    surfaceContainerHigh = Color(0xFFE7E5E1),
    surfaceContainerHighest = Color(0xFFE0DFDA),
    surfaceVariant = Color(0xFFEAF0F3),
    onSurfaceVariant = Color(0xFF40515D),
    outline = Color(0xFF71828D),
    outlineVariant = Color(0xFFD8D7D2),
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

/**
 * Opaque, high-contrast colors for colour e-ink panels. These deliberately avoid subtle tonal
 * surfaces and translucent accents, which wash out or resemble display ghosting on the device.
 */
private val ColorEinkColors = lightColorScheme(
    primary = Color(0xFF003F8F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0057B8),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFB83A00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF25C05),
    onSecondaryContainer = Color.Black,
    tertiary = Color(0xFF007A3D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF009B50),
    onTertiaryContainer = Color.Black,
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceDim = Color(0xFFCCCCCC),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF2F2F2),
    surfaceContainer = Color(0xFFE8E8E8),
    surfaceContainerHigh = Color(0xFFDADADA),
    surfaceContainerHighest = Color(0xFFCCCCCC),
    surfaceVariant = Color(0xFFD4D4D4),
    onSurfaceVariant = Color.Black,
    outline = Color.Black,
    outlineVariant = Color(0xFF505050),
    error = Color(0xFF9B0000),
    onError = Color.White,
    errorContainer = Color(0xFFFFB4A8),
    onErrorContainer = Color.Black,
    inverseSurface = Color.Black,
    inverseOnSurface = Color.White,
    inversePrimary = Color(0xFF70A8FF),
    scrim = Color.Black,
    surfaceTint = Color.Transparent
)

private val CharcoalColors = darkColorScheme(
    primary = Color(0xFFFFB84A),
    onPrimary = Color(0xFF2B1A00),
    primaryContainer = Color(0xFF523600),
    onPrimaryContainer = Color(0xFFFFDFA7),
    secondary = Color(0xFFA9D7F2),
    onSecondary = Color(0xFF073447),
    secondaryContainer = Color(0xFF203C4B),
    onSecondaryContainer = Color(0xFFC9E8F8),
    tertiary = Color(0xFFC7C7CC),
    onTertiary = Color(0xFF2A292D),
    background = Color(0xFF0D0D0F),
    onBackground = Color(0xFFF1F1F3),
    surface = Color(0xFF151517),
    surfaceContainerLowest = Color(0xFF0D0D0F),
    surfaceContainerLow = Color(0xFF1B1C20),
    surfaceContainer = Color(0xFF202226),
    surfaceContainerHigh = Color(0xFF25282D),
    surfaceContainerHighest = Color(0xFF2B3036),
    onSurface = Color(0xFFF1F1F3),
    surfaceVariant = Color(0xFF222226),
    onSurfaceVariant = Color(0xFFC8C7CC),
    outline = Color(0xFF929198),
    outlineVariant = Color(0xFF424147),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val WarmBlackColors = darkColorScheme(
    primary = Color(0xFFFFB84A),
    onPrimary = Color(0xFF2B1A00),
    primaryContainer = Color(0xFF523600),
    onPrimaryContainer = Color(0xFFFFDFA7),
    secondary = Color(0xFFA9D7F2),
    onSecondary = Color(0xFF073447),
    secondaryContainer = Color(0xFF203C4B),
    onSecondaryContainer = Color(0xFFC9E8F8),
    tertiary = Color(0xFFD5C4AE),
    onTertiary = Color(0xFF392F23),
    background = Color(0xFF100E0B),
    onBackground = Color(0xFFF4EEE6),
    surface = Color(0xFF191612),
    surfaceContainerLowest = Color(0xFF100E0B),
    surfaceContainerLow = Color(0xFF1D1914),
    surfaceContainer = Color(0xFF241F19),
    surfaceContainerHigh = Color(0xFF2B251F),
    surfaceContainerHighest = Color(0xFF332C24),
    onSurface = Color(0xFFF4EEE6),
    surfaceVariant = Color(0xFF28231D),
    onSurfaceVariant = Color(0xFFD1C6B9),
    outline = Color(0xFF9D9184),
    outlineVariant = Color(0xFF4B433A),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val OledBlackColors = darkColorScheme(
    primary = Color(0xFFA8CDE0),
    onPrimary = Color(0xFF073447),
    primaryContainer = Color(0xFF1C3D4A),
    onPrimaryContainer = Color(0xFFC8E8F7),
    secondary = Color(0xFF7FB9D3),
    onSecondary = Color(0xFF062A38),
    secondaryContainer = Color(0xFF164052),
    onSecondaryContainer = Color(0xFFBCE9FA),
    tertiary = Color(0xFF9AB7C5),
    onTertiary = Color(0xFF0B2733),
    tertiaryContainer = Color(0xFF2A4B5A),
    onTertiaryContainer = Color(0xFFD3ECF7),
    background = Color.Black,
    onBackground = Color(0xFFF5F5F6),
    surface = Color(0xFF101010),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF121212),
    surfaceContainer = Color(0xFF171717),
    surfaceContainerHigh = Color(0xFF1D1D1D),
    surfaceContainerHighest = Color(0xFF262626),
    onSurface = Color(0xFFF5F5F6),
    surfaceVariant = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0xFFCECDD2),
    outline = Color(0xFF96959B),
    outlineVariant = Color(0xFF3E3E42),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

internal fun appColorSchemeForTheme(
    themeMode: AppThemeMode,
    systemDark: Boolean
): ColorScheme = when (themeMode) {
    AppThemeMode.FOLLOW_SYSTEM -> if (systemDark) CharcoalColors else LightColors
    AppThemeMode.LIGHT -> LightColors
    AppThemeMode.COLOR_EINK -> ColorEinkColors
    AppThemeMode.CHARCOAL -> CharcoalColors
    AppThemeMode.WARM_BLACK -> WarmBlackColors
    AppThemeMode.OLED_BLACK -> OledBlackColors
}

private val LagrangeTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 23.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.35.sp
    )
)

private val LagrangeShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(34.dp)
)

@Composable
fun BookOrbitTheme(
    themeMode: AppThemeMode = AppThemeMode.FOLLOW_SYSTEM,
    content: @Composable () -> Unit
) {
    val colors = appColorSchemeForTheme(
        themeMode = themeMode,
        systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    )
    val colorEinkTheme = isColorEinkTheme(themeMode)
    CompositionLocalProvider(LocalColorEinkTheme provides colorEinkTheme) {
        MaterialTheme(
            colorScheme = colors,
            typography = LagrangeTypography,
            shapes = LagrangeShapes
        ) {
            // Always provided, so switching it does not rebuild the screen underneath.
            CompositionLocalProvider(
                LocalRippleConfiguration provides tapRippleConfiguration(
                    reduceMotion = LocalReduceMotion.current,
                    colorEinkTheme = colorEinkTheme,
                    default = LocalRippleConfiguration.current
                ),
                content = content
            )
        }
    }
}

/**
 * A tap ripple animates for several frames on top of the screen change it starts, and on an e-ink
 * panel every changed frame is a refresh. Reduce Motion and the Colour e-ink theme make the press
 * and drag ripples transparent, so a tap changes no pixels. The ripple still runs, it just draws
 * nothing. Focus and hover keep their highlights, so keyboard and D-pad users can still see where
 * they are; a null configuration would remove those too.
 */
internal fun tapRippleConfiguration(
    reduceMotion: Boolean,
    colorEinkTheme: Boolean,
    default: RippleConfiguration?
): RippleConfiguration? {
    if (default == null || !(reduceMotion || colorEinkTheme)) return default
    val alpha = default.rippleAlpha ?: RippleDefaults.RippleAlpha
    return RippleConfiguration(
        color = default.color,
        rippleAlpha = RippleAlpha(
            draggedAlpha = 0f,
            focusedAlpha = alpha.focusedAlpha,
            hoveredAlpha = alpha.hoveredAlpha,
            pressedAlpha = 0f
        )
    )
}
