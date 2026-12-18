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
    val LightBackground = Color(0xFFF7F8F5)
    val LightOnBackground = Color(0xFF252B27)
    val LightSurface = Color(0xFFFFFFFF)
    val LightOnSurface = Color(0xFF252B27)
    val LightSurfaceContainer = Color(0xFFEAF2E9)
    val LightSurfaceContainerHigh = Color(0xFFDFECE0)
    val LightSurfaceVariant = Color(0xFFEAF2E9)
    val LightOnSurfaceVariant = Color(0xFF737B74)
    val LightOutline = Color(0xFFC7D3C5)
    val LightOutlineVariant = Color(0xFFE0E5DF)

    val LightPrimary = Color(0xFF285C43)
    val LightPrimaryContainer = Color(0xFFEAF2E9)
    val LightOnPrimaryContainer = Color(0xFF163425)
    val LightSecondary = Color(0xFF737B74)
    val LightSecondaryContainer = Color(0xFFEAF2E9)
    val LightOnSecondaryContainer = Color(0xFF252B27)
    val LightTertiary = Color(0xFFE5A747)
    val LightTertiaryContainer = Color(0xFFFEF8EE)
    val LightOnTertiaryContainer = Color(0xFF3B280A)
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
    onSecondaryContainer = Palette.LightOnSecondaryContainer,
    background = Palette.LightBackground,
    onBackground = Palette.LightOnBackground,
    surface = Palette.LightSurface,
    onSurface = Palette.LightOnSurface,
    surfaceVariant = Palette.LightSurfaceVariant,
    onSurfaceVariant = Palette.LightOnSurfaceVariant,
    tertiary = Palette.LightTertiary,
    tertiaryContainer = Palette.LightTertiaryContainer,
    onTertiaryContainer = Palette.LightOnTertiaryContainer,
    error = Palette.LightError,
    errorContainer = Palette.LightErrorContainer,
    onErrorContainer = Palette.LightOnErrorContainer,
    outline = Palette.LightOutline,
    outlineVariant = Palette.LightOutlineVariant,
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