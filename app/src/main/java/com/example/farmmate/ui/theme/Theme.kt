package com.example.farmmate.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/**
 * App theme. Dynamic (wallpaper-based) color is intentionally NOT used: the app's colors carry
 * meaning (green = received, amber = owed) and were checked for contrast, which wallpaper colors
 * cannot guarantee.
 */
@Composable
fun FarmMateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) FarmDarkColors else FarmLightColors,
        typography = FarmTypography,
        shapes = FarmShapes,
        content = content,
    )
}