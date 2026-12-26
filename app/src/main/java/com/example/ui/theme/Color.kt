package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Daylight core palette
val DawnBackground = Color(0xFFF6F7FB)
val DaylightInk = Color(0xFF1C2140)
val DaylightSun = Color(0xFFFFB547)
val DaylightCoral = Color(0xFFF2766B)
val DaylightTwilight = Color(0xFF5B5FC7)
val NightBackground = Color(0xFF12152B)

// Light theme neutrals (quiet & flat)
val DawnSurface = Color(0xFFFFFFFF)
val DawnSurfaceSubtle = Color(0xFFECEEF6)
val DawnDivider = Color(0xFFE1E4F0)
val DawnInkSecondary = Color(0xFF4F5575)
val DawnInkMuted = Color(0xFF636987)
val DawnOutline = Color(0xFFC8CDE0)

// Dark theme neutrals (quiet & flat)
val NightSurface = Color(0xFF1A1E3A)
val NightSurfaceSubtle = Color(0xFF23284A)
val NightDivider = Color(0xFF2B3156)
val NightInkPrimary = Color(0xFFF2F3FA)
val NightInkSecondary = Color(0xFFB0B6D6)
val NightInkMuted = Color(0xFF8C93B7)
val NightOutline = Color(0xFF39406B)
val TwilightSoftDark = Color(0xFF8C90EC)

// Sky progression stops (dawn -> day -> golden -> sunset -> twilight -> night)
val SkyDawnTop = Color(0xFFCFD8F6)
val SkyDawnBottom = Color(0xFFFCE2D4)
val SkyDayTop = Color(0xFF9AC5F4)
val SkyDayBottom = Color(0xFFE9F2FB)
val SkyGoldenTop = Color(0xFF7B9FE0)
val SkyGoldenBottom = Color(0xFFFFDFB2)
val SkySunsetTop = Color(0xFF5B5FC7)
val SkySunsetBottom = Color(0xFFF7A79B)
val SkyTwilightTop = Color(0xFF262A5E)
val SkyTwilightBottom = Color(0xFF5B5FC7)
val SkyNightTop = Color(0xFF12152B)
val SkyNightBottom = Color(0xFF252A54)

// Sun & horizon accents
val SunGlowLight = Color(0x66FFB547)
val SunGlowCoral = Color(0x55F2766B)
val MoonLight = Color(0xFFF0F2FF)
val HorizonMistLight = Color(0x33FFFFFF)
val HorizonMistDark = Color(0x22FFFFFF)

// Status accents (high contrast on both themes; dark ink always used on sun/coral fills)
val StatusHealthyLight = Color(0xFF216E52)
val StatusHealthyDark = Color(0xFF7BD3B0)
val StatusWarningLight = DaylightCoral
val StatusWarningDark = DaylightSun
