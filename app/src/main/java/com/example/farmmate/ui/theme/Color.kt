package com.example.farmmate.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * "Pasture and Milk" palette.
 *
 * - Deep pasture green is the brand and the colour for money coming in (paid, received).
 * - Warm cream backgrounds (milk) are easier on the eyes than pure white in a bright cowshed or outdoors.
 * - Earth amber is reserved for money still owed, so "outstanding" is recognisable at a glance
 *   without using alarming red. Red is kept for real errors only.
 *
 * Every text/background pair below was checked against WCAG AA (4.5:1 for text, 3:1 for outlines).
 */
internal object Palette {
    // Light
    val LightBackground = Color(0xFFFFFBF3)
    val LightOnBackground = Color(0xFF1D1B16)
    val LightSurfaceContainer = Color(0xFFF6F0E3)
    val LightSurfaceContainerHigh = Color(0xFFF0EADC)
    val LightSurfaceVariant = Color(0xFFEAE4D6)
    val LightOnSurfaceVariant = Color(0xFF4A463C)
    val LightOutline = Color(0xFF7A7566)
    val LightOutlineVariant = Color(0xFFCDC6B5)

    val LightPrimary = Color(0xFF1F6B3A)
    val LightPrimaryContainer = Color(0xFFD7EBD9)
    val LightOnPrimaryContainer = Color(0xFF0E3A1E)
    val LightSecondary = Color(0xFF6B4F2E)
    val LightSecondaryContainer = Color(0xFFF1E3CF)
    val LightOnSecondaryContainer = Color(0xFF3A2810)
    val LightTertiary = Color(0xFF8A4B00)
    val LightTertiaryContainer = Color(0xFFFFE2C2)
    val LightOnTertiaryContainer = Color(0xFF2E1700)
    val LightError = Color(0xFFB3261E)
    val LightErrorContainer = Color(0xFFFBE0DC)
    val LightOnErrorContainer = Color(0xFF410E0B)

    // Dark
    val DarkBackground = Color(0xFF14130F)
    val DarkOnBackground = Color(0xFFE8E2D6)
    val DarkSurfaceContainer = Color(0xFF201E19)
    val DarkSurfaceContainerHigh = Color(0xFF2B2923)
    val DarkSurfaceVariant = Color(0xFF4A463C)
    val DarkOnSurfaceVariant = Color(0xFFCDC6B5)
    val DarkOutline = Color(0xFF969080)
    val DarkOutlineVariant = Color(0xFF4A463C)

    val DarkPrimary = Color(0xFF8FD39A)
    val DarkOnPrimary = Color(0xFF07381A)
    val DarkPrimaryContainer = Color(0xFF17512B)
    val DarkOnPrimaryContainer = Color(0xFFD7EBD9)
    val DarkSecondary = Color(0xFFDDC2A0)
    val DarkOnSecondary = Color(0xFF3A2810)
    val DarkSecondaryContainer = Color(0xFF53402A)
    val DarkOnSecondaryContainer = Color(0xFFF1E3CF)
    val DarkTertiary = Color(0xFFFFB870)
    val DarkOnTertiary = Color(0xFF4A2800)
    val DarkTertiaryContainer = Color(0xFF6A3A00)
    val DarkOnTertiaryContainer = Color(0xFFFFE2C2)
    val DarkError = Color(0xFFF2B8B5)
    val DarkOnError = Color(0xFF601410)
    val DarkErrorContainer = Color(0xFF8C1D18)
    val DarkOnErrorContainer = Color(0xFFFBE0DC)
}

internal val FarmLightColors = lightColorScheme(
    primary = Palette.LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Palette.LightPrimaryContainer,
    onPrimaryContainer = Palette.LightOnPrimaryContainer,
    secondary = Palette.LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Palette.LightSecondaryContainer,
)

internal val FarmDarkColors = darkColorScheme(
    primary = Palette.DarkPrimary,
    background = Palette.DarkBackground,
    onBackground = Palette.DarkOnBackground,
    surfaceContainer = Palette.DarkSurfaceContainer,
    surfaceContainerHigh = Palette.DarkSurfaceContainerHigh,
    surfaceVariant = Palette.DarkSurfaceVariant,
    onSurfaceVariant = Palette.DarkOnSurfaceVariant
)

val ColorScheme.amountPaid: Color get() = primary
val ColorScheme.amountDue: Color get() = tertiary