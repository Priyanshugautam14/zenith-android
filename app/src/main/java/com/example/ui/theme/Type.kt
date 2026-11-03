package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

/** Geist — the same typeface as the web app. */
val Geist = FontFamily(
    Font(R.font.geist_400, FontWeight.Normal),
    Font(R.font.geist_500, FontWeight.Medium),
    Font(R.font.geist_600, FontWeight.SemiBold),
    Font(R.font.geist_700, FontWeight.Bold),
)

private val base = Typography()
private fun TextStyle.g(spacing: Float = -0.1f) = copy(fontFamily = Geist, letterSpacing = spacing.sp)

val Typography = Typography(
    displayLarge = base.displayLarge.g(-1.2f), displayMedium = base.displayMedium.g(-1f), displaySmall = base.displaySmall.g(-0.8f),
    headlineLarge = base.headlineLarge.g(-0.6f).copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = base.headlineMedium.g(-0.5f).copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.g(-0.4f).copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.g(-0.3f).copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.g(-0.2f), titleSmall = base.titleSmall.g(-0.1f),
    bodyLarge = base.bodyLarge.g(-0.15f), bodyMedium = base.bodyMedium.g(-0.1f), bodySmall = base.bodySmall.g(0f),
    labelLarge = base.labelLarge.g(0f), labelMedium = base.labelMedium.g(0.3f), labelSmall = base.labelSmall.g(0.6f),
)
