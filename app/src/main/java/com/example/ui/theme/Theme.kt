package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Zenith Pro — same palette as the web app.
private val ZenithLight = lightColorScheme(
    primary = ZLightAccent, onPrimary = Color.White,
    primaryContainer = Color(0xFFE1E0FF), onPrimaryContainer = Color(0xFF07006C),
    secondary = ZLightGood, onSecondary = Color.White,
    secondaryContainer = Color(0xFFD4F5E6), onSecondaryContainer = Color(0xFF002113),
    tertiary = ZLightWarn, onTertiary = Color.White,
    error = ZLightBad, onError = Color.White,
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = ZLightBg, onBackground = ZLightInk,
    surface = ZLightSurface, onSurface = ZLightInk,
    surfaceVariant = ZLightBorder, onSurfaceVariant = ZLightInk2,
    surfaceContainerLowest = Color(0xFFF4F3FA), surfaceContainerLow = ZLightSurface,
    surfaceContainer = ZLightSurface, surfaceContainerHigh = ZLightSurface2, surfaceContainerHighest = Color(0xFFE6E5EF),
    outline = ZLightMuted, outlineVariant = ZLightBorder,
    inverseSurface = ZDarkSurface, inverseOnSurface = ZDarkInk, inversePrimary = ZDarkAccent,
)

private val ZenithDark = darkColorScheme(
    primary = ZDarkAccent, onPrimary = ZDarkOnAccent,
    primaryContainer = Color(0xFF2F2EBE), onPrimaryContainer = Color(0xFFE1E0FF),
    secondary = ZDarkGood, onSecondary = Color(0xFF003824),
    secondaryContainer = Color(0xFF005236), onSecondaryContainer = Color(0xFF6FFBBE),
    tertiary = ZDarkWarn, onTertiary = Color(0xFF472A00),
    error = ZDarkBad, onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = ZDarkBg, onBackground = ZDarkInk,
    surface = ZDarkSurface, onSurface = ZDarkInk,
    surfaceVariant = ZDarkBorder, onSurfaceVariant = ZDarkInk2,
    surfaceContainerLowest = ZDarkLowest, surfaceContainerLow = ZDarkSurface,
    surfaceContainer = Color(0xFF1E1F25), surfaceContainerHigh = ZDarkSurface2, surfaceContainerHighest = Color(0xFF34343A),
    outline = ZDarkMuted, outlineVariant = ZDarkBorder,
    inverseSurface = ZDarkInk, inverseOnSurface = Color(0xFF2F3036), inversePrimary = ZLightAccent,
)

// Tighter corners, as in the web design.
private val ZenithShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(10.dp),
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) ZenithDark else ZenithLight,
        typography = Typography,
        shapes = ZenithShapes,
        content = content
    )
}
