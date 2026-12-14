package com.example.farmmate.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * App theme. Dynamic (wallpaper-based) colour is intentionally NOT used: the app's colours carry
 * meaning (green = received, amber = owed) and were checked for contrast, which wallpaper colours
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