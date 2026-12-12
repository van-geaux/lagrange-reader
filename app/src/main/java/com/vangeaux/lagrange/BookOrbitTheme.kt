package com.vangeaux.lagrange

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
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

private val OrbitNavy = Color(0xFF102A43)
private val OrbitNavyDeep = Color(0xFF071B2B)
private val OrbitAmber = Color(0xFFF0B429)
private val OrbitPaper = Color(0xFFF8F7F4)
private val OrbitSurface = Color.White
private val OrbitSlate = Color(0xFF486581)
private val OrbitMist = Color(0xFFD9E2EC)

internal val LocalColorEinkTheme = staticCompositionLocalOf { false }

internal fun isColorEinkTheme(themeMode: AppThemeMode): Boolean =
    themeMode == AppThemeMode.COLOR_EINK

private val LightColors = lightColorScheme(
    primary = OrbitNavy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEAF2),
    onPrimaryContainer = OrbitNavyDeep,
    secondary = Color(0xFF8A5A00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDEA1),
    onSecondaryContainer = Color(0xFF2B1A00),
    tertiary = OrbitSlate,
    onTertiary = Color.White,
    background = OrbitPaper,
    onBackground = OrbitNavyDeep,
    surface = OrbitSurface,
    onSurface = OrbitNavyDeep,
    surfaceDim = Color(0xFFE8E6E2),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F1F2),
    surfaceContainer = Color(0xFFE9ECEF),
    surfaceContainerHigh = Color(0xFFE1E5E8),
    surfaceContainerHighest = Color(0xFFD8DEE3),
    surfaceVariant = Color(0xFFEAF0F3),
    onSurfaceVariant = Color(0xFF40515D),
    outline = Color(0xFF71828D),
    outlineVariant = OrbitMist,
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
    primary = Color(0xFFA8CDE0),
    onPrimary = Color(0xFF0B3445),
    primaryContainer = Color(0xFF263E49),
    onPrimaryContainer = Color(0xFFD0EAF5),
    secondary = OrbitAmber,
    onSecondary = Color(0xFF422D00),
    secondaryContainer = Color(0xFF55400D),
    onSecondaryContainer = Color(0xFFFFDEA1),
    tertiary = Color(0xFFC7C7CC),
    onTertiary = Color(0xFF2A292D),
    background = Color(0xFF0D0F12),
    onBackground = Color(0xFFF1F1F3),
    surface = Color(0xFF15181C),
    onSurface = Color(0xFFF1F1F3),
    surfaceDim = Color(0xFF0D0F12),
    surfaceBright = Color(0xFF303740),
    surfaceContainerLowest = Color(0xFF0B0D10),
    surfaceContainerLow = Color(0xFF191D22),
    surfaceContainer = Color(0xFF1D2228),
    surfaceContainerHigh = Color(0xFF252B32),
    surfaceContainerHighest = Color(0xFF303740),
    surfaceVariant = Color(0xFF22272D),
    onSurfaceVariant = Color(0xFFC8C7CC),
    outline = Color(0xFF929198),
    outlineVariant = Color(0xFF424147),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val WarmBlackColors = darkColorScheme(
    primary = Color(0xFFB7D4E2),
    onPrimary = Color(0xFF123542),
    primaryContainer = Color(0xFF294751),
    onPrimaryContainer = Color(0xFFD2ECF7),
    secondary = OrbitAmber,
    onSecondary = Color(0xFF422D00),
    secondaryContainer = Color(0xFF57420E),
    onSecondaryContainer = Color(0xFFFFDEA1),
    tertiary = Color(0xFFD5C4AE),
    onTertiary = Color(0xFF392F23),
    background = Color(0xFF100E0B),
    onBackground = Color(0xFFF4EEE6),
    surface = Color(0xFF191612),
    onSurface = Color(0xFFF4EEE6),
    surfaceDim = Color(0xFF100E0B),
    surfaceBright = Color(0xFF393228),
    surfaceContainerLowest = Color(0xFF100E0B),
    surfaceContainerLow = Color(0xFF211C17),
    surfaceContainer = Color(0xFF27211B),
    surfaceContainerHigh = Color(0xFF302A22),
    surfaceContainerHighest = Color(0xFF393228),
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
    secondary = OrbitAmber,
    onSecondary = Color(0xFF422D00),
    secondaryContainer = Color(0xFF4C3908),
    onSecondaryContainer = Color(0xFFFFDEA1),
    tertiary = Color(0xFFCCCCD0),
    onTertiary = Color(0xFF29292C),
    background = Color.Black,
    onBackground = Color(0xFFF5F5F6),
    surface = Color(0xFF101010),
    onSurface = Color(0xFFF5F5F6),
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF202020),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF101010),
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF181818),
    surfaceContainerHighest = Color(0xFF202020),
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

internal val OrbitTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 17.sp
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
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.1.sp
    )
)

private val OrbitShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(30.dp)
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
    CompositionLocalProvider(LocalColorEinkTheme provides isColorEinkTheme(themeMode)) {
        MaterialTheme(
            colorScheme = colors,
            typography = OrbitTypography,
            shapes = OrbitShapes,
            content = content
        )
    }
}
