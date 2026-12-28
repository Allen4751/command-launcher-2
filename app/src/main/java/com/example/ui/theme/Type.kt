package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Single configuration constant for the launcher's primary typeface.
 *
 * Uses Inter (SIL OFL) bundled locally in `res/font/` across four authentic
 * static weights (Regular 400, Medium 500, SemiBold 600, Bold 700) — the
 * closest open-source equivalent to Apple's proprietary SF Pro. To swap in a
 * licensed font later, replace these four Font resources here.
 */
val LAUNCHER_PRIMARY_FONT_FAMILY: FontFamily = FontFamily(
    Font(resId = R.font.inter_regular, weight = FontWeight.Normal),
    Font(resId = R.font.inter_medium, weight = FontWeight.Medium),
    Font(resId = R.font.inter_semibold, weight = FontWeight.SemiBold),
    Font(resId = R.font.inter_bold, weight = FontWeight.Bold)
)

/**
 * Consistent iOS-inspired typographic hierarchy with tight letter-spacing.
 */
val AuraTypography = Typography(
    // Large screen titles (e.g., Settings, Apps header)
    displayLarge = TextStyle(
        fontFamily = LAUNCHER_PRIMARY_FONT_FAMILY,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.75).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = LAUNCHER_PRIMARY_FONT_FAMILY,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = LAUNCHER_PRIMARY_FONT_FAMILY,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = LAUNCHER_PRIMARY_FONT_FAMILY,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = LAUNCHER_PRIMARY_FONT_FAMILY,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp
    ),
    titleSmall = TextStyle(
        fontFamily = LAUNCHER_PRIMARY_FONT_FAMILY,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.15).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = LAUNCHER_PRIMARY_FONT_FAMILY,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.15).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = LAUNCHER_PRIMARY_FONT_FAMILY,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.1).sp
    ),
    bodySmall = TextStyle(
        fontFamily = LAUNCHER_PRIMARY_FONT_FAMILY,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp
    ),
    // App labels & section headers
    labelLarge = TextStyle(
        fontFamily = LAUNCHER_PRIMARY_FONT_FAMILY,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.1).sp
    ),
    labelMedium = TextStyle(
        fontFamily = LAUNCHER_PRIMARY_FONT_FAMILY,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        letterSpacing = (-0.05).sp
    ),
    labelSmall = TextStyle(
        fontFamily = LAUNCHER_PRIMARY_FONT_FAMILY,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.05.sp
    )
)
