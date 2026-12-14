package com.example.farmmate.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.farmmate.R

/**
 * Mukta (SIL Open Font License, see app/licenses/Mukta-OFL.txt).
 *
 * One family designed for both Latin and Devanagari, so English and Nepali text share the same
 * weight, colour and rhythm instead of mixing a Latin font with a fallback Devanagari font.
 * It is bundled in res/font, so it works offline and does not depend on Google Play Services.
 */
val Mukta = FontFamily(
    Font(R.font.mukta_regular, FontWeight.Light),
    Font(R.font.mukta_medium, FontWeight.Medium),
    Font(R.font.mukta_semibold, FontWeight.SemiBold),
    Font(R.font.mukta_bold, FontWeight.Bold),
)

// Devanagari has tall matras above and below the line. Line heights are about 1.5x the font size and
// trimming is disabled so the marks are never clipped.
private val FarmLineHeight = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

private fun style(size: TextUnit, line: TextUnit, weight: FontWeight = FontWeight.Normal) =
    TextStyle(
        fontFamily = Mukta,
        fontSize = size,
        lineHeight = line,
        fontWeight = weight,
        lineHeightStyle = FarmLineHeight,
        // Tabular figures: every digit has the same width, so amounts line up in lists and reports.
        fontFeatureSettings = "tnum",
    )

/**
 * Larger than the Material defaults: body text is 16-18sp, nothing smaller than 12sp.
 * Which style to use for what:
 *  - headlineSmall  big numbers on stat cards
 *  - titleLarge     screen section headings
 *  - titleMedium    customer names, row amounts, field-group labels
 *  - bodyLarge      primary readable text
 *  - bodyMedium     secondary row text (dates, quantities)
 *  - labelLarge     buttons
 *  - labelSmall     sync badges and bottom-navigation labels
 */
val FarmTypography = Typography(
    displayLarge = style(48.sp, 60.sp, FontWeight.SemiBold),
    displayMedium = style(40.sp, 52.sp, FontWeight.SemiBold),
    displaySmall = style(34.sp, 46.sp, FontWeight.SemiBold),
    headlineLarge = style(30.sp, 42.sp, FontWeight.SemiBold),
    headlineMedium = style(28.sp, 40.sp, FontWeight.SemiBold),
    headlineSmall = style(26.sp, 38.sp, FontWeight.SemiBold),
    titleLarge = style(22.sp, 32.sp, FontWeight.SemiBold),
    titleMedium = style(18.sp, 28.sp, FontWeight.SemiBold),
    titleSmall = style(16.sp, 24.sp, FontWeight.Medium),
    bodyLarge = style(18.sp, 28.sp),
    bodyMedium = style(16.sp, 24.sp),
    bodySmall = style(14.sp, 22.sp),
    labelLarge = style(16.sp, 24.sp, FontWeight.Medium),
    labelMedium = style(14.sp, 20.sp, FontWeight.Medium),
    labelSmall = style(12.sp, 18.sp, FontWeight.Medium),
)