package com.example.farmmate.ui.theme

import androidx.compose.ui.unit.dp

/** Shared spacing and size constants, so screens stay consistent and touch targets stay large. */
object Dimens {
    val ScreenPadding = 16.dp
    val ItemSpacing = 12.dp
    val FieldSpacing = 14.dp
    val CardPadding = 12.dp

    /** Minimum touch target (Material and Android accessibility guidance). */
    val MinTouchTarget = 48.dp

    /** Standard form buttons. */
    val ButtonHeight = 56.dp

    /** The "Record Milk Delivery" button on the dashboard, the most used control in the app. */
    val PrimaryActionHeight = 64.dp
}