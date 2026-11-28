package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

/**
 * Apple iOS (San Francisco / SF Pro) optical typography pairing for Android:
 * - Apple's proprietary SF Pro font is restricted to Apple platforms, so we pair
 *   Inter Tight (>=20 sp Display titles, matching SF Pro Display optical tracking)
 *   with Inter (<20 sp Text/UI labels, matching SF Pro Text optical legibility).
 * - Declaring only FontWeight.Normal on each bundled static TTF allows Android's
 *   text engine to render genuine SemiBold/Bold weight contrast across every title.
 */
val SfProDisplayFamily = FontFamily(
    Font(R.font.inter_tight, FontWeight.Normal)
)

val SfProTextFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal)
)

// Backwards-compatible aliases
val InterFontFamily = SfProTextFamily
val DisplayFontFamily = SfProDisplayFamily
val BodyFontFamily = SfProTextFamily
val MonoFontFamily = SfProTextFamily

val WaylineTypography = Typography(
    // iOS Large Title — 32 sp Bold (SF Pro Display optical tracking)
    displaySmall = TextStyle(
        fontFamily = SfProDisplayFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.45).sp
    ),
    // iOS Title 2 — 24 sp Bold
    headlineMedium = TextStyle(
        fontFamily = SfProDisplayFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.38).sp
    ),
    // iOS Title 3 — 20 sp SemiBold
    headlineSmall = TextStyle(
        fontFamily = SfProDisplayFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.35).sp
    ),
    // iOS Navigation Title — 18 sp SemiBold
    titleLarge = TextStyle(
        fontFamily = SfProTextFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.38).sp
    ),
    // iOS Headline — 17 sp SemiBold (Person names, primary row titles)
    titleMedium = TextStyle(
        fontFamily = SfProTextFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.41).sp
    ),
    // iOS Callout — 15 sp SemiBold
    titleSmall = TextStyle(
        fontFamily = SfProTextFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.24).sp
    ),
    // iOS Body — 16 sp Regular (Messages and inputs)
    bodyLarge = TextStyle(
        fontFamily = SfProTextFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.32).sp
    ),
    // iOS Subhead — 14 sp Regular (Subtitles & supporting descriptions)
    bodyMedium = TextStyle(
        fontFamily = SfProTextFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.15).sp
    ),
    // iOS Footnote — 13 sp Medium (Timestamps, distances, tabular figures)
    bodySmall = TextStyle(
        fontFamily = SfProTextFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.08).sp
    ),
    // iOS Button Label — 15 sp SemiBold
    labelLarge = TextStyle(
        fontFamily = SfProTextFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.24).sp
    ),
    // iOS Footnote / Distance — 13 sp Medium
    labelMedium = TextStyle(
        fontFamily = SfProTextFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.08).sp
    ),
    // iOS Caption 1 — 12 sp Medium (Tab bar labels)
    labelSmall = TextStyle(
        fontFamily = SfProTextFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp
    )
)
