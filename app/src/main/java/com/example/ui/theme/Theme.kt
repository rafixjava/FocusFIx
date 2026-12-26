package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DaylightLightColorScheme = lightColorScheme(
    primary = DaylightTwilight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7E8FA),
    onPrimaryContainer = DaylightInk,
    secondary = DaylightSun,
    onSecondary = DaylightInk, // dark ink on sun for high contrast
    secondaryContainer = Color(0xFFFFF0D4),
    onSecondaryContainer = DaylightInk,
    tertiary = DaylightCoral,
    onTertiary = DaylightInk, // dark ink on coral for high contrast
    tertiaryContainer = Color(0xFFFDE4E1),
    onTertiaryContainer = DaylightInk,
    error = DaylightCoral,
    onError = DaylightInk,
    errorContainer = Color(0xFFFDE4E1),
    onErrorContainer = DaylightInk,
    background = DawnBackground,
    onBackground = DaylightInk,
    surface = DawnBackground,
    onSurface = DaylightInk,
    surfaceVariant = DawnSurfaceSubtle,
    onSurfaceVariant = DawnInkSecondary,
    outline = DawnOutline,
    outlineVariant = DawnDivider,
    surfaceContainerLowest = DawnSurface,
    surfaceContainerLow = DawnBackground,
    surfaceContainer = DawnSurfaceSubtle,
    surfaceContainerHigh = Color(0xFFE5E8F2),
    surfaceContainerHighest = Color(0xFFDCDEF0),
)

private val DaylightDarkColorScheme = darkColorScheme(
    primary = TwilightSoftDark,
    onPrimary = NightBackground,
    primaryContainer = Color(0xFF282D5C),
    onPrimaryContainer = NightInkPrimary,
    secondary = DaylightSun,
    onSecondary = DaylightInk, // dark ink on sun for high contrast
    secondaryContainer = Color(0xFF3E3122),
    onSecondaryContainer = Color(0xFFFFE1AD),
    tertiary = DaylightCoral,
    onTertiary = DaylightInk, // dark ink on coral for high contrast
    tertiaryContainer = Color(0xFF42272D),
    onTertiaryContainer = Color(0xFFFFD6D2),
    error = DaylightCoral,
    onError = DaylightInk,
    errorContainer = Color(0xFF42272D),
    onErrorContainer = Color(0xFFFFD6D2),
    background = NightBackground,
    onBackground = NightInkPrimary,
    surface = NightBackground,
    onSurface = NightInkPrimary,
    surfaceVariant = NightSurfaceSubtle,
    onSurfaceVariant = NightInkSecondary,
    outline = NightOutline,
    outlineVariant = NightDivider,
    surfaceContainerLowest = NightSurface,
    surfaceContainerLow = NightBackground,
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceSubtle,
    surfaceContainerHighest = Color(0xFF2E345D),
)

val FocusLockShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Immutable
data class FocusLockSemanticColors(
    val healthy: Color,
    val warning: Color,
    val sun: Color,
    val coral: Color,
    val twilight: Color,
    val divider: Color,
    val mutedInk: Color,
    val onAccentInk: Color,
)

val LocalFocusSemanticColors = staticCompositionLocalOf {
    FocusLockSemanticColors(
        healthy = StatusHealthyLight,
        warning = StatusWarningLight,
        sun = DaylightSun,
        coral = DaylightCoral,
        twilight = DaylightTwilight,
        divider = DawnDivider,
        mutedInk = DawnInkMuted,
        onAccentInk = DaylightInk,
    )
}

@Composable
fun FocusLockTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DaylightDarkColorScheme else DaylightLightColorScheme
    val semanticColors = FocusLockSemanticColors(
        healthy = if (darkTheme) StatusHealthyDark else StatusHealthyLight,
        warning = if (darkTheme) StatusWarningDark else StatusWarningLight,
        sun = DaylightSun,
        coral = DaylightCoral,
        twilight = if (darkTheme) TwilightSoftDark else DaylightTwilight,
        divider = if (darkTheme) NightDivider else DawnDivider,
        mutedInk = if (darkTheme) NightInkMuted else DawnInkMuted,
        onAccentInk = DaylightInk,
    )

    CompositionLocalProvider(LocalFocusSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FocusLockTypography,
            shapes = FocusLockShapes,
            content = content,
        )
    }
}
