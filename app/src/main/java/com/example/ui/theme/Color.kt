package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ---- Zenith Pro palette (same tokens as the web app) ----
// Dark
val ZDarkBg = Color(0xFF121318)
val ZDarkSurface = Color(0xFF1A1B21)
val ZDarkSurface2 = Color(0xFF292A2F)
val ZDarkLowest = Color(0xFF0D0E13)
val ZDarkBorder = Color(0xFF2E2E38)
val ZDarkInk = Color(0xFFE3E1E9)
val ZDarkInk2 = Color(0xFFC7C4D7)
val ZDarkMuted = Color(0xFF908FA0)
val ZDarkAccent = Color(0xFFC0C1FF)
val ZDarkOnAccent = Color(0xFF1000A9)
val ZDarkGood = Color(0xFF4EDEA3)
val ZDarkBad = Color(0xFFFFB4AB)
val ZDarkWarn = Color(0xFFFFB95F)
// Light
val ZLightBg = Color(0xFFFAF8FF)
val ZLightSurface = Color(0xFFFFFFFF)
val ZLightSurface2 = Color(0xFFEEEDF6)
val ZLightBorder = Color(0xFFE4E2EE)
val ZLightInk = Color(0xFF1A1B21)
val ZLightInk2 = Color(0xFF464554)
val ZLightMuted = Color(0xFF777586)
val ZLightAccent = Color(0xFF494BD6)
val ZLightGood = Color(0xFF006C49)
val ZLightBad = Color(0xFFBA1A1A)
val ZLightWarn = Color(0xFF8C5A00)

// Legacy raw names kept so older references still compile
val LightPolishBg = ZLightBg
val LightPolishSurface = ZLightSurface
val LightPolishBorder = ZLightBorder
val LightPolishTextPrimary = ZLightInk
val LightPolishTextSecondary = ZLightInk2
val DarkPolishBg = ZDarkBg
val DarkPolishSurface = ZDarkSurface
val DarkPolishBorder = ZDarkBorder
val DarkPolishTextPrimary = ZDarkInk
val DarkPolishTextSecondary = ZDarkInk2
val DeepPurpleDark = ZDarkAccent
val MediumPurpleDark = ZDarkAccent
val LightPurpleDark = Color(0xFF2F2EBE)
val AccentWhite = Color(0xFFFFFFFF)

// ---- Theme-aware accents: follow light/dark automatically ----
val MediumPurple: Color
    @Composable get() = MaterialTheme.colorScheme.primary
val EmeraldGreen: Color
    @Composable get() = MaterialTheme.colorScheme.secondary
val ErrorRed: Color
    @Composable get() = MaterialTheme.colorScheme.error
val SoftRed: Color
    @Composable get() = MaterialTheme.colorScheme.error
val GoldenOrange: Color
    @Composable get() = MaterialTheme.colorScheme.tertiary

val PolishBg: Color
    @Composable get() = MaterialTheme.colorScheme.background
val PolishSurface: Color
    @Composable get() = MaterialTheme.colorScheme.surface
val PolishBorder: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceVariant
val PolishBorderActive: Color
    @Composable get() = MaterialTheme.colorScheme.primary
val PolishTextPrimary: Color
    @Composable get() = MaterialTheme.colorScheme.onBackground
val PolishTextSecondary: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
/** Darkest layer (sidebar / input wells on web). */
val PolishLowest: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainerLowest
/** Muted text for labels and meta lines. */
val PolishMuted: Color
    @Composable get() = MaterialTheme.colorScheme.outline

// Emerald Precision (form cards) mapped onto the Zenith palette
val PrecisionBg = ZDarkBg
val PrecisionSurface = ZDarkSurface
val PrecisionSurfaceLow = ZDarkLowest
val PrecisionEmerald = ZDarkGood
val PrecisionTextSecondary = ZDarkInk2
val PrecisionOutline = ZDarkBorder

/** Soft accent fill (web: --accent-soft) and the accent ink drawn on it. */
val LightPurple: Color
    @Composable get() = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
val DeepPurple: Color
    @Composable get() = MaterialTheme.colorScheme.primary
